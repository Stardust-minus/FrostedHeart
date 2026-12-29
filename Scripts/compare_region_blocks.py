#!/usr/bin/env python3
"""Compare n*n chunks of two saves block by block.

Usage: compare_region_blocks.py WORLD_A WORLD_B CHUNK_X CHUNK_Z N

Reads the region files directly (pass WORLD/DIM1 for the End) and compares block states, biomes, height maps,
block entities, structures, post-processing lists and scheduled ticks. Exit code 0 means identical. Needs numpy.
"""
import json
import struct
import sys
import zlib
from functools import lru_cache
from pathlib import Path

import numpy as np

NUMBERS = {1: ">b", 2: ">h", 3: ">i", 4: ">q", 5: ">f", 6: ">d"}
OTHER_FIELDS = ("Heightmaps", "block_entities", "structures", "CarvingMasks", "PostProcessing", "block_ticks", "fluid_ticks")
UNORDERED_FIELDS = ("block_entities", "block_ticks", "fluid_ticks")


class NbtReader:
    def __init__(self, data):
        self.data = data
        self.pos = 0

    def number(self, fmt):
        value = struct.unpack_from(fmt, self.data, self.pos)[0]
        self.pos += struct.calcsize(fmt)
        return value

    def raw(self, length):
        value = self.data[self.pos:self.pos + length]
        self.pos += length
        return value

    def string(self):
        return self.raw(self.number(">H")).decode("utf8", "replace")

    def payload(self, tag):
        if tag in NUMBERS:
            return self.number(NUMBERS[tag])
        if tag == 7:
            return self.raw(self.number(">i"))
        if tag == 8:
            return self.string()
        if tag == 9:
            element = self.number(">b")
            return [self.payload(element) for _ in range(self.number(">i"))]
        if tag == 10:
            compound = {}
            while (child := self.number(">b")) != 0:
                name = self.string()
                compound[name] = self.payload(child)
            return compound
        if tag == 11:
            return np.frombuffer(self.raw(4 * self.number(">i")), ">i4")
        if tag == 12:
            return np.frombuffer(self.raw(8 * self.number(">i")), ">u8").astype(np.uint64)
        raise ValueError(f"unknown NBT tag {tag}")

    def root(self):
        tag = self.number(">b")
        self.string()
        return self.payload(tag)


@lru_cache(maxsize=None)
def region(world, x, z):
    path = Path(world, "region", f"r.{x}.{z}.mca")
    return path.read_bytes() if path.exists() else b""


def chunk(world, x, z):
    data = region(world, x >> 5, z >> 5)
    if not data:
        return None
    offset = (struct.unpack_from(">I", data, 4 * ((x & 31) + (z & 31) * 32))[0] >> 8) * 4096
    if offset == 0:
        return None
    length, compression = struct.unpack_from(">IB", data, offset)
    if compression != 2:
        raise ValueError(f"unsupported compression {compression}")
    return NbtReader(zlib.decompress(data[offset + 5:offset + 4 + length])).root()


def palette_name(entry):
    if isinstance(entry, str):
        return entry
    properties = ",".join(f"{key}={value}" for key, value in sorted(entry.get("Properties", {}).items()))
    return f"{entry['Name']}[{properties}]" if properties else entry["Name"]


def unpack(container, size, min_bits):
    """Names of all entries of a paletted container, as an array of its size."""
    palette = np.array([palette_name(entry) for entry in container["palette"]], dtype=object)
    if "data" not in container or len(palette) == 1:
        return np.repeat(palette[:1], size)
    bits = max(min_bits, (len(palette) - 1).bit_length())
    per_long = 64 // bits
    index = np.arange(size)
    shifted = container["data"][index // per_long] >> ((index % per_long) * bits).astype(np.uint64)
    return palette[(shifted & np.uint64((1 << bits) - 1)).astype(np.int64)]


def plain(value):
    if isinstance(value, dict):
        return {key: plain(value[key]) for key in sorted(value)}
    if isinstance(value, list):
        return [plain(entry) for entry in value]
    if isinstance(value, np.ndarray):
        return value.tolist()
    return value.hex() if isinstance(value, bytes) else value


def field(data, name):
    value = plain(data.get(name))
    if value and name in UNORDERED_FIELDS:
        return sorted(value, key=lambda entry: json.dumps(entry, sort_keys=True))
    if value and name == "PostProcessing":
        return [sorted(section) for section in value]
    return value


def main():
    world_a, world_b = sys.argv[1:3]
    start_x, start_z, count = map(int, sys.argv[3:6])
    totals = dict(chunks=0, missing=0, blocks=0, non_air=0, block_diff=0, chunks_with_block_diff=0, biome_diff=0)
    fields, changes, states, biomes = {}, {}, set(), set()
    for z in range(start_z, start_z + count):
        for x in range(start_x, start_x + count):
            a, b = chunk(world_a, x, z), chunk(world_b, x, z)
            if a is None or b is None:
                totals["missing"] += 1
                continue
            totals["chunks"] += 1
            sections_a, sections_b = ({s["Y"]: s for s in c["sections"] if "block_states" in s} for c in (a, b))
            if a["Status"] != b["Status"] or set(sections_a) != set(sections_b):
                fields["status or sections"] = fields.get("status or sections", 0) + 1
            chunk_diff = 0
            for y in sorted(set(sections_a) & set(sections_b)):
                blocks_a, blocks_b = (unpack(s[y]["block_states"], 4096, 4) for s in (sections_a, sections_b))
                states.update(palette_name(entry) for entry in sections_a[y]["block_states"]["palette"])
                totals["blocks"] += 4096
                totals["non_air"] += int(np.count_nonzero(blocks_a != "minecraft:air"))
                different = np.nonzero(blocks_a != blocks_b)[0]
                chunk_diff += len(different)
                for i in different:
                    position = (x * 16 + int(i & 15), y * 16 + int(i >> 8), z * 16 + int(i >> 4 & 15))
                    change = changes.setdefault(f"{blocks_a[i]} -> {blocks_b[i]}", [0, position])
                    change[0] += 1
                biomes_a, biomes_b = (unpack(s[y]["biomes"], 64, 1) for s in (sections_a, sections_b))
                biomes.update(biomes_a)
                totals["biome_diff"] += int(np.count_nonzero(biomes_a != biomes_b))
            totals["block_diff"] += chunk_diff
            totals["chunks_with_block_diff"] += chunk_diff > 0
            for name in OTHER_FIELDS:
                if field(a, name) != field(b, name):
                    fields[name] = fields.get(name, 0) + 1
    print(json.dumps(totals))
    print(f"distinct block states {len(states)}, biomes {len(biomes)}; chunks with other differences: {fields}")
    for change, (number, position) in sorted(changes.items(), key=lambda item: -item[1][0])[:15]:
        print(f"  {number} {change}, first at {position}")
    return int(bool(totals["block_diff"] or totals["biome_diff"] or totals["missing"] or fields))


if __name__ == "__main__":
    sys.exit(main())
