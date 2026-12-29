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

package com.teammoeg.frostedheart.content.water.event;

import com.teammoeg.frostedheart.FHMain;
import com.teammoeg.frostedheart.FHNetwork;
import com.teammoeg.frostedheart.bootstrap.common.FHCapabilities;
import com.teammoeg.frostedheart.bootstrap.common.FHMobEffects;
import com.teammoeg.frostedheart.content.water.capability.WaterLevelCapability;
import com.teammoeg.frostedheart.content.water.item.FluidBottleItem;
import com.teammoeg.frostedheart.content.water.network.PlayerWaterLevelSyncPacket;
import com.teammoeg.frostedheart.content.water.util.WaterLevelUtil;
import com.teammoeg.frostedheart.infrastructure.config.FHConfig;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;



@Mod.EventBusSubscriber(modid = FHMain.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class WaterCommonEvents {

    @SubscribeEvent
    public static void attachToPlayer(AttachCapabilitiesEvent<Entity> event) {
        //Common capabilities
        if (event.getObject() instanceof Player player) {
            if (!(player instanceof FakePlayer)) {
                event.addCapability(FHMain.rl("water_level"), FHCapabilities.PLAYER_WATER_LEVEL.provider());
            }
        }
    }

    @SubscribeEvent
    public static void onLivingEntityUseItemEventFinish(LivingEntityUseItemEvent.Finish event) {
        LivingEntity entity = event.getEntity();
        ItemStack stack = event.getItem();
        if (entity instanceof ServerPlayer player) {
            WaterLevelUtil.drink(player, stack);
            //FHNetwork.sendPlayer(player, new PlayerDrinkWaterMessage());
        }
    }

    /** 玻璃瓶右击雪时装成一瓶雪；右击水仍由原版处理 / Glass bottles scoop snow; water stays with vanilla. */
    @SubscribeEvent
    public static void onGlassBottleScoopSnow(PlayerInteractEvent.RightClickItem event) {
        if (!event.getItemStack().is(Items.GLASS_BOTTLE)) return;
        ItemStack held = FluidBottleItem.scoopSnowWithGlassBottle(event.getItemStack(), event.getEntity(), event.getLevel());
        if (held.isEmpty()) return;
        event.getEntity().setItemInHand(event.getHand(), held);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof ServerPlayer player) {
            if (WaterLevelUtil.canPlayerAddWaterExhaustionLevel(player)) {
                WaterLevelCapability.getCapability(player).ifPresent(data -> {
                    if (entity.isSprinting()) {
                        data.addExhaustion(player, 0.12f);
                    } else data.addExhaustion(player, 0.07f);
                });
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerEventClone(PlayerEvent.Clone event) {
        boolean flag;
        Player player = event.getEntity();
        flag = !(player instanceof FakePlayer) && player instanceof ServerPlayer;
        if (FHConfig.SERVER.NUTRITION.resetWaterLevelInDeath.get()) {
            flag = flag && !event.isWasDeath();
        }
        if (flag) {
        	event.getOriginal().reviveCaps();
        	WaterLevelCapability.getCapability(player).ifPresent(date -> {
                WaterLevelCapability.getCapability(event.getOriginal()).ifPresent(t -> {
                    date.setWaterLevel(t.getWaterLevel());
                    date.setWaterExhaustionLevel(t.getWaterExhaustionLevel());
                    date.setWaterSaturationLevel(t.getWaterSaturationLevel());
                });
            });
            WaterLevelCapability.getCapability(player).ifPresent(t -> FHNetwork.INSTANCE.sendPlayer((ServerPlayer) player, new PlayerWaterLevelSyncPacket(t.getWaterLevel(), t.getWaterSaturationLevel(), t.getWaterExhaustionLevel())));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedInEvent(PlayerEvent.PlayerLoggedInEvent event) {
        syncToNewClientPlayer(event);
    }

    /** 客户端在重生和换维度时会新建玩家，水分回到默认的满值，要等下一次耗水才会纠正。 */
    @SubscribeEvent
    public static void onPlayerRespawnEvent(PlayerEvent.PlayerRespawnEvent event) {
        syncToNewClientPlayer(event);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimensionEvent(PlayerEvent.PlayerChangedDimensionEvent event) {
        syncToNewClientPlayer(event);
    }

    private static void syncToNewClientPlayer(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            WaterLevelCapability.syncToClient(player);
        }
    }
/*
    @SubscribeEvent
    public static void EntityJoinWorldEvent(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof ServerPlayer serverPlayer && !(entity instanceof FakePlayer)) {
            WaterLevelCapability.getCapability(serverPlayer).ifPresent(t -> FHNetwork.INSTANCE.sendPlayer(serverPlayer, new PlayerWaterLevelSyncPacket(t.getWaterLevel(), t.getWaterSaturationLevel(), t.getWaterExhaustionLevel())));
        }
    }*/


    /**
     * 每个玩家每 tick 结算一次口渴。
     * <p>
     * 这个方法以前没有区分阶段，开始和结束各执行一遍，现有手感是按两遍调出来的。改为只在结束阶段执行后，
     * 会累加的量（移动耗水、恢复效果、回血及其消耗、和平难度恢复）一次结算两份；
     * 第二遍本来就无效的量（受伤无敌时间内的缺水伤害、已经加上的虚弱和缓慢、同步包）只结算一份。
     * <p>
     * Settles thirst once per player tick. It used to run in both phases, so amounts that added up are now settled
     * twice as large, while the second dehydration hit, effects and sync packet never had any effect and stay single.
     */
    @SubscribeEvent
    public static void onPlayerTickEvent(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        Level level = player.level();
        if (!(player instanceof ServerPlayer)) return;
        if(player.isCreative() || player.isSpectator()) return;
        long tick = level.getGameTime();
        if (WaterLevelUtil.canPlayerAddWaterExhaustionLevel(player)) {
            if (tick % 40 == 0) {
                if (player.onGround() || player.isInWater()) {
                    double x = player.getDeltaMovement().length();
                    if (x < 5) {
                        WaterLevelCapability.getCapability(player).ifPresent(dataW -> {
                            if (player.isSprinting()) {
                                dataW.addExhaustion(player, (float) (x / 7.5));
                            } else dataW.addExhaustion(player, (float) (x / 15));
                        });
                    }
                }
            }

            if (tick % 10 == 0) {
                //WaterRestoring effect
                MobEffectInstance effectInstance1 = player.getEffect(FHMobEffects.WATER_RESTORING.get());
                if (effectInstance1 != null) {
                    WaterLevelCapability.getCapability(player).ifPresent(data -> {
                        data.restoreWater(player, 2);
                    });
                }

                //Thirty State
                // TODO: no need for this. we already punish for thirst in addExhaust
//                MobEffectInstance effectInstance = player.getEffect(FHMobEffects.THIRST.get());
//                if (effectInstance != null) {
//                    WaterLevelCapability.getCapability(player).ifPresent(data -> {
//                        data.addExhaustion(player, 0.07f + 0.05f * effectInstance.getAmplifier());
//                    });
//                }
            }
        }
        //Punishment/Reward - 30s
        if (tick % 600 == 0 && !(player instanceof FakePlayer)) {
            WaterLevelCapability.getCapability(player).ifPresent(data -> {
                if (!player.isCreative()) {
                    data.punishment(player);
                    // Two rounds instead of one doubled one: the second must stop when the first
                    // has healed the player fully or has used up the water it needs.
                    data.award(player);
                    data.award(player);
                }
            });
        }
        //Restore water level in Peaceful difficulty mode - 3s
        if (tick % 60 == 0 && !(player instanceof FakePlayer)) {
            if (level.getDifficulty() == Difficulty.PEACEFUL) {
                WaterLevelCapability.getCapability(player).ifPresent(data -> {
                    data.restoreWater(player, 4);
                });
            }
        }
        //Update water between server and client - 30s
        if (tick % 600 == 0 && !(player instanceof FakePlayer) && !level.isClientSide()) {
            WaterLevelCapability.getCapability(player).ifPresent(data -> {
                FHNetwork.INSTANCE.sendPlayer((ServerPlayer) player, new PlayerWaterLevelSyncPacket(data.getWaterLevel(), data.getWaterSaturationLevel(), data.getWaterExhaustionLevel()));
            });
        }
    }

    @SubscribeEvent
    public static void onBlockBreakEvent(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (WaterLevelUtil.canPlayerAddWaterExhaustionLevel(player) && !player.level().isClientSide()) {
            WaterLevelCapability.getCapability(player).ifPresent(data -> data.addExhaustion(player, 0.005f));
        }
    }

}
