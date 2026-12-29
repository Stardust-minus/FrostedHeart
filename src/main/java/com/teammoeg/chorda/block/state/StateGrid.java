/*
 * Copyright (c) 2026 TeamMoeg
 *
 * This file is part of Frosted Heart.
 *
 * Frosted Heart is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3.
 *
 * Frosted Heart is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Frosted Heart. If not, see <https://www.gnu.org/licenses/>.
 *
 */

package com.teammoeg.chorda.block.state;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import com.google.common.collect.ForwardingTable;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;

import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Stand-in for the {@code Map<property values, state>} which
 * {@link net.minecraft.world.level.block.state.StateDefinition} builds only to
 * let every state look up its neighbours.
 *
 * <p>The vanilla map is keyed by property maps. The hash of such a map is the sum
 * of its entry hashes, so a block with many boolean properties puts thousands of
 * states into a few hundred hash values and every lookup degrades to a linear
 * search. {@code frostedheart:heat_pipe} has 14 boolean properties (16384 states)
 * and took several seconds to construct.
 *
 * <p>The states are created in cartesian product order (first property varies
 * slowest), so a neighbour is reached by index arithmetic. The index data is
 * shared by all states of the definition and each state keeps only a
 * {@link Neighbours} view, instead of its own {@code ArrayTable}.
 *
 * <p>Instances are filled and read by one state definition constructor; the
 * {@link Neighbours} views are immutable and can be read from any thread.
 */
public final class StateGrid<S extends StateHolder<?, S>> extends LinkedHashMap<Map<Property<?>, Comparable<?>>, S> {
	private static final long serialVersionUID = 1L;

	private final transient List<S> states = new ArrayList<>();
	private transient Property<?>[] properties;
	private transient Object[][] values;
	private transient int[] strides;
	private transient int cursor;

	/** Records the next state in creation order. The key is implied by the position. */
	@Override
	public S put(Map<Property<?>, Comparable<?>> key, S state) {
		states.add(state);
		return null;
	}

	@Override
	public int size() {
		return states.size();
	}

	@Override
	public boolean isEmpty() {
		return states.isEmpty();
	}

	@Override
	public Collection<S> values() {
		return states;
	}

	/**
	 * Creates the neighbour view of a state. The state definition asks for its
	 * states in creation order, so the position is normally the running cursor.
	 */
	public Table<Property<?>, Comparable<?>, S> neighboursOf(StateHolder<?, S> state) {
		if (properties == null)
			index(state.getValues());
		int position = cursor < states.size() && states.get(cursor) == state ? cursor : identityIndex(state);
		cursor = position + 1;
		return new Neighbours<>(this, position);
	}

	private void index(Map<Property<?>, Comparable<?>> firstValues) {
		Property<?>[] properties = firstValues.keySet().toArray(new Property<?>[0]);
		values = new Object[properties.length][];
		strides = new int[properties.length];
		int stride = 1;
		for (int i = properties.length - 1; i >= 0; i--) {
			values[i] = properties[i].getPossibleValues().toArray();
			strides[i] = stride;
			stride *= values[i].length;
		}
		if (stride != states.size())
			throw new IllegalStateException("Expected " + stride + " states but got " + states.size());
		this.properties = properties;
	}

	private int identityIndex(StateHolder<?, S> state) {
		for (int i = 0; i < states.size(); i++)
			if (states.get(i) == state)
				return i;
		throw new IllegalArgumentException("Unknown state " + state);
	}

	private static int indexOf(Object[] array, Object element) {
		for (int i = 0; i < array.length; i++)
			if (array[i] == element)
				return i;
		for (int i = 0; i < array.length; i++)
			if (array[i].equals(element))
				return i;
		return -1;
	}

	/**
	 * The {@code neighbours} table of one state: {@code get(property, value)} is the
	 * state which differs only in that property.
	 */
	private static final class Neighbours<S extends StateHolder<?, S>> extends ForwardingTable<Property<?>, Comparable<?>, S> {
		private final StateGrid<S> grid;
		private final int position;

		Neighbours(StateGrid<S> grid, int position) {
			this.grid = grid;
			this.position = position;
		}

		@Override
		@Nullable
		public S get(@Nullable Object property, @Nullable Object value) {
			int row = indexOf(grid.properties, property);
			if (row < 0)
				return null;
			Object[] values = grid.values[row];
			int target = indexOf(values, value);
			if (target < 0)
				return null;
			int stride = grid.strides[row];
			int current = position / stride % values.length;
			return target == current ? null : grid.states.get(position + (target - current) * stride);
		}

		/** Full copy for callers which need more than {@link #get}; vanilla has none. */
		@Override
		protected Table<Property<?>, Comparable<?>, S> delegate() {
			Table<Property<?>, Comparable<?>, S> table = HashBasedTable.create();
			for (int row = 0; row < grid.properties.length; row++)
				for (Object value : grid.values[row]) {
					S neighbour = get(grid.properties[row], value);
					if (neighbour != null)
						table.put(grid.properties[row], (Comparable<?>) value, neighbour);
				}
			return table;
		}
	}
}
