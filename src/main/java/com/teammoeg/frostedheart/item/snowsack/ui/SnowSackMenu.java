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

package com.teammoeg.frostedheart.item.snowsack.ui;

import com.teammoeg.frostedheart.bootstrap.common.FHMenuTypes;
import com.teammoeg.frostedheart.item.snowsack.SnowSackItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

//不建议开发时参考此类
public class SnowSackMenu extends AbstractContainerMenu {
    /** 雪袋所在的玩家物品栏槽位。只记位置，不记物品对象：创造模式和容器同步都会换掉槽位里的对象 */
    private final Slot sackSlot;
    private final Player player;
    private final DataSlot snowAmount;
    private final DataSlot autoPickupEnabled;
    private final DataSlot deleteOverflowEnabled;
    /** 上次播放声音时的雪量 */
    private int heardSnowAmount;

    // 用于客户端构造
    public SnowSackMenu(int windowId, Inventory playerInventory, FriendlyByteBuf data) {
        this(windowId, playerInventory, data.readInt());
    }

    /**
     * @param sackSlotIndex 雪袋在 {@link Player#inventoryMenu} 中的槽位编号
     */
    public SnowSackMenu(int windowId, Inventory playerInventory, int sackSlotIndex) {
        super(FHMenuTypes.SNOW_SACK.get(), windowId);
        this.player = playerInventory.player;
        this.sackSlot = player.inventoryMenu.getSlot(sackSlotIndex);
        ItemStack snowSack = getSnowSack();

        // 添加雪球和雪块槽位（横向排列）
        this.addSlot(new SnowSackSlot(this, Items.SNOWBALL, 70, 35)); // 雪球槽位
        this.addSlot(new SnowSackSlot(this, Items.SNOW_BLOCK, 98, 35)); // 雪块槽位

        // 添加玩家物品栏槽位
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 9; j++) {
                Slot slot = new Slot(playerInventory, j + i * 9 + 9, 8 + j * 18, 84 + i * 18);
                if (slot.getItem().getItem() instanceof SnowSackItem) {
                    slot = LockedSlot.convert(slot);
                }
                this.addSlot(slot);
            }
        }

        // 添加玩家快捷栏槽位
        for (int k = 0; k < 9; k++) {
            Slot slot = new Slot(playerInventory, k, 8 + k * 18, 142);
            if (slot.getItem().getItem() instanceof SnowSackItem) {
                slot = LockedSlot.convert(slot);
            }
            this.addSlot(slot);
        }
        
        // 创建数据槽用于同步雪的数量和自动拾取设置
        // 雪量直接读写雪袋。副手槽不在本菜单里，雪袋物品不会随菜单同步，客户端的雪袋只能靠这个数值跟上服务端
        this.snowAmount = new DataSlot() {
            @Override
            public int get() {
                return SnowSackItem.getSnowAmount(getSnowSack());
            }

            @Override
            public void set(int amount) {
                SnowSackItem.setSnowAmount(getSnowSack(), amount);
                updateSnowAmount();
            }
        };
        this.autoPickupEnabled = DataSlot.standalone();
        this.deleteOverflowEnabled = DataSlot.standalone();
        this.addDataSlot(this.snowAmount);
        this.addDataSlot(this.autoPickupEnabled);
        this.addDataSlot(this.deleteOverflowEnabled);

        // 初始化数据
        this.heardSnowAmount = getSnowAmount();
        this.autoPickupEnabled.set(SnowSackItem.isAutoPickupEnabled(snowSack) ? 1 : 0);
        this.deleteOverflowEnabled.set(SnowSackItem.isDeleteOverflowEnabled(snowSack) ? 1 : 0);
    }

    /**
     * @return 打开的雪袋现在的物品堆，雪袋已不在原槽位时返回空
     */
    public ItemStack getSnowSack() {
        ItemStack stack = sackSlot.getItem();
        return stack.getItem() instanceof SnowSackItem ? stack : ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        return !getSnowSack().isEmpty();
    }

    /**
     * 原版拖拽分发按“显示数量 + 分到的数量”整体写回槽位，对按雪量换算的槽位会凭空增加雪。
     */
    @Override
    public boolean canDragTo(@NotNull Slot slot) {
        return !(slot instanceof SnowSackSlot);
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) {
        ItemStack itemStack = ItemStack.EMPTY;
        ItemStack snowSack = getSnowSack();
        Slot slot = this.slots.get(index);

        if (slot.hasItem()) {
            ItemStack itemStack1 = slot.getItem();
            itemStack = itemStack1.copy();

            // 如果点击的是雪球或雪块槽位
            if (index == 0 || index == 1) {
                // 尝试将物品移入玩家物品栏
                ItemStack itemStack2 = itemStack1.copy();
                if (!this.moveItemStackTo(itemStack2, 2, 38, true)) {
                    return ItemStack.EMPTY;
                }
                
                // 从雪袋中实际扣除已转移的物品对应的雪量
                int transferredAmount = itemStack1.getCount() - itemStack2.getCount();
                if (transferredAmount > 0) {
                    SnowSackItem.removeSnow(snowSack, transferredAmount * SnowSackItem.snowPerItem(itemStack.getItem()));
                }

                onSnowMoved();

                // 返回EMPTY以防止重复调用
                return ItemStack.EMPTY;
            } 
            // 如果点击的是玩家物品栏中的槽位
            else if (index >= 2) {
                // 检查是否是雪球或雪块
                int snowPerItem = SnowSackItem.snowPerItem(itemStack1.getItem());
                if (snowPerItem > 0) {
                    // 尝试将雪球或雪块转换为雪并存储
                    int count = itemStack1.getCount();
                    int converted = SnowSackItem.convertItemToSnow(snowSack, itemStack1.getItem(), count);
                    int remaining = count - (converted / snowPerItem);
                    
                    if (remaining > 0) {
                        itemStack1.setCount(remaining);
                    } else {
                        slot.set(ItemStack.EMPTY);
                    }
                    
                    onSnowMoved();
                    return ItemStack.EMPTY;
                }
                
                // 尝试将物品移入玩家物品栏的其他位置
                if (index < 29) {
                    if (!this.moveItemStackTo(itemStack1, 29, 38, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < 38) {
                    if (!this.moveItemStackTo(itemStack1, 2, 29, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            }

            if (itemStack1.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (itemStack1.getCount() == itemStack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, itemStack1);
        }

        return itemStack;
    }
    
    /**
     * 雪量与上次不同时播放声音。显示的雪量总是取自雪袋，不需要另外更新。
     */
    public void updateSnowAmount() {
        if (heardSnowAmount != getSnowAmount()) {
            onSnowMoved();
        }
    }

    private void onSnowMoved() {
        heardSnowAmount = getSnowAmount();
        // 单人游戏的服务端也在客户端进程里，声音引擎只能由客户端线程调用
        if (player.level().isClientSide) {
            player.playSound(SoundEvents.POWDER_SNOW_PLACE, 0.8F, 0.8F + player.getRandom().nextFloat()*0.2F);
        }
    }
    
    // 获取当前雪的数量
    public int getSnowAmount() {
        return this.snowAmount.get();
    }
    
    // 获取自动拾取设置状态
    public boolean isAutoPickupEnabled() {
        return this.autoPickupEnabled.get() == 1;
    }

    public boolean isDeleteOverflowEnabled() {
        return this.deleteOverflowEnabled.get() == 1;
    }

    public int getMaxSnowAmount() {
        return SnowSackItem.getMaxSnowAmount(getSnowSack());
    }
    
    // 切换自动拾取设置
    public void toggleAutoPickup() {
        boolean newValue = !isAutoPickupEnabled();
        SnowSackItem.setAutoPickup(getSnowSack(), newValue);
        this.autoPickupEnabled.set(newValue ? 1 : 0);
        // 确保更改同步到客户端
        this.broadcastChanges();
    }

    public void toggleDeleteOverflow() {
        boolean newValue = !isDeleteOverflowEnabled();
        SnowSackItem.setDeleteOverflow(getSnowSack(), newValue);
        this.deleteOverflowEnabled.set(newValue ? 1 : 0);
        // 确保更改同步到客户端
        this.broadcastChanges();
    }

    @Override
    public void clicked(int pSlotId, int pButton, @NotNull ClickType pClickType, @NotNull Player pPlayer) {
        // 数字键和副手键直接读写物品栏，会绕过 LockedSlot 把打开的雪袋换走
        if (pClickType == ClickType.SWAP && sackSlot.container == pPlayer.getInventory()
                && sackSlot.getContainerSlot() == pButton) {
            return;
        }
        if(pSlotId < 0 || pSlotId >= this.slots.size()){
            super.clicked(pSlotId, pButton, pClickType, pPlayer);
            return;
        }
        if(! (getSlot(pSlotId) instanceof SnowSackSlot)){
            super.clicked(pSlotId, pButton, pClickType, pPlayer);
            // 拿着雪右击雪袋时，SnowSackItem 已经播放过声音
            heardSnowAmount = getSnowAmount();
            return;
        }
        if(pClickType == ClickType.PICKUP){
            doSnowSackSlotPickupClick(pSlotId, pButton, pPlayer);
            return;
        }
        if(pClickType == ClickType.SWAP){
            doSnowSackSlotSwapClick(pSlotId, pButton, pPlayer);
            return;
        }
        super.clicked(pSlotId, pButton, pClickType, pPlayer);
    }

    /**
     * 对AbstractContainerMenu.clicked(pSlotId, pButton, pClickType, pPlayer);进行一些修改
     */
    private void doSnowSackSlotPickupClick(int pSlotId, int pButton, Player pPlayer) {
        if (pButton == 0 || pButton == 1) {
            ClickAction clickaction = pButton == 0 ? ClickAction.PRIMARY : ClickAction.SECONDARY;
            if (pSlotId < 0) {
                return;
            }
            Slot slot7 = this.slots.get(pSlotId);
            ItemStack itemstack9 = slot7.getItem();
            ItemStack itemstack10 = this.getCarried();
            pPlayer.updateTutorialInventoryAction(itemstack10, slot7.getItem(), clickaction);

            if (!net.minecraftforge.common.ForgeHooks.onItemStackedOn(itemstack9, itemstack10, slot7, clickaction, pPlayer,
                    new SlotAccess() {//AbstractContainerMenu的createCarriedSlotAccess()是私有的！我只好把方法内容也复制来了
                public @NotNull ItemStack get() {
                    return SnowSackMenu.this.getCarried();
                }
                public boolean set(@NotNull ItemStack p_150452_) {
                    SnowSackMenu.this.setCarried(p_150452_);
                    return true;
                }
            }/*createCarriedSlotAccess()*/))
                if (itemstack9.isEmpty()) {
                    if (!itemstack10.isEmpty()) {
                        int i3 = clickaction == ClickAction.PRIMARY ? itemstack10.getCount() : 1;
                        this.setCarried(slot7.safeInsert(itemstack10, i3));
                    }
                } else if (slot7.mayPickup(pPlayer)) {
                    if (itemstack10.isEmpty()) {
                        int j3 = clickaction == ClickAction.PRIMARY ? itemstack9.getCount() : (itemstack9.getCount() + 1) / 2;
                        Optional<ItemStack> optional1 = slot7.tryRemove(j3, Integer.MAX_VALUE, pPlayer);
                        optional1.ifPresent((p_150421_) -> {
                            this.setCarried(p_150421_);
                            slot7.onTake(pPlayer, p_150421_);
                        });
                    } else if (slot7.mayPlace(itemstack10)) {
                        //不管手上是否与格子里的物品相同，统统尝试变成雪塞进袋子
                        int k3 = clickaction == ClickAction.PRIMARY ? itemstack10.getCount() : 1;
                        this.setCarried(slot7.safeInsert(itemstack10, k3));
                    } else if (ItemStack.isSameItemSameTags(itemstack9, itemstack10)) {
                        Optional<ItemStack> optional = slot7.tryRemove(itemstack9.getCount(), itemstack10.getMaxStackSize() - itemstack10.getCount(), pPlayer);
                        optional.ifPresent((p_150428_) -> {
                            itemstack10.grow(p_150428_.getCount());
                            slot7.onTake(pPlayer, p_150428_);
                        });
                    }
                }

            slot7.setChanged();

        }
    }

    private void doSnowSackSlotSwapClick(int pSlotId, int pButton, Player pPlayer) {
        Inventory inventory = pPlayer.getInventory();
        Slot slot2 = this.slots.get(pSlotId);
        ItemStack itemstack3 = inventory.getItem(pButton);
        ItemStack itemstack6 = slot2.getItem();//SnowSackSlot的物品
        if (!itemstack3.isEmpty() || !itemstack6.isEmpty()) {
            if (itemstack3.isEmpty()) {
                if (slot2.mayPickup(pPlayer)) {
                    inventory.setItem(pButton, itemstack6);
                    slot2.tryRemove(itemstack6.getCount(), slot2.getItem().getCount(), pPlayer);
                    slot2.onTake(pPlayer, itemstack6);
                }
            }
            /*
            我只需要利用swap快速取出物品的功能，其它的不需要
            else if (itemstack6.isEmpty()) {
                if (slot2.mayPlace(itemstack3)) {
                    int i2 = slot2.getMaxStackSize(itemstack3);
                    if (itemstack3.getCount() > i2) {
                        slot2.setByPlayer(itemstack3.split(i2));
                    } else {
                        inventory.setItem(pButton, ItemStack.EMPTY);
                        slot2.setByPlayer(itemstack3);
                    }
                }
            } else if (slot2.mayPickup(pPlayer) && slot2.mayPlace(itemstack3)) {
                int j2 = slot2.getMaxStackSize(itemstack3);
                if (itemstack3.getCount() > j2) {
                    slot2.setByPlayer(itemstack3.split(j2));
                    slot2.onTake(pPlayer, itemstack6);
                    if (!inventory.add(itemstack6)) {
                        pPlayer.drop(itemstack6, true);
                    }
                } else {
                    inventory.setItem(pButton, itemstack6);
                    slot2.setByPlayer(itemstack3);
                    slot2.onTake(pPlayer, itemstack6);
                }
            }
            */
        }
    }
}