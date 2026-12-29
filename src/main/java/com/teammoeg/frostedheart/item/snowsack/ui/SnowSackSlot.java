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

import com.teammoeg.frostedheart.item.snowsack.SnowSackItem;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class SnowSackSlot extends Slot {
    private final Item slotItem;
    private final SnowSackMenu menu;

    public SnowSackSlot(SnowSackMenu menu, Item slotItem, int xPosition, int yPosition) {
        super(new SimpleContainer(2), 0, xPosition, yPosition);
        this.slotItem = slotItem;
        this.menu = menu;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        // 检查是否是雪相关物品
        int snowPerItem = SnowSackItem.snowPerItem(stack.getItem());
        if(snowPerItem == 0){
            //不是雪的不准放
            return false;
        }
        
        //检查雪袋是否已满
        ItemStack snowSack = menu.getSnowSack();
        if(snowSack.getItem() instanceof SnowSackItem snowSackItem){
            //袋子不满才可以放
            return SnowSackItem.getSnowAmount(snowSack) <= (snowSackItem.maxSnowAmount() - snowPerItem);
        }
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        // 只有当雪袋中有足够的雪时才能取走物品
        return SnowSackItem.getSnowAmount(menu.getSnowSack()) >= SnowSackItem.snowPerItem(slotItem);
    }

    @Override
    public ItemStack getItem() {
        // 根据槽位索引返回对应的物品
        int snowAmount = SnowSackItem.getSnowAmount(menu.getSnowSack());
        int maxStackSize = slotItem.getMaxStackSize();
        // 显示可以取出的物品数量
        int itemCount = Math.min(maxStackSize, snowAmount / SnowSackItem.snowPerItem(slotItem));
        return new ItemStack(slotItem, itemCount);
    }

    /**
     * 显示内容由雪袋的雪量算出，这里不改雪量。服务端同步槽位时也会调用本方法，真正的雪量由{@link SnowSackMenu}的雪量数据槽同步。
     */
    @Override
    public void set(ItemStack stack) {
        this.setChanged();
    }

    // 添加setByPlayer方法以处理玩家放置物品的情况
    @Override
    public void setByPlayer(ItemStack stack) {
        // 如果是雪球或雪块，将其转换为雪并存储到雪袋中
        if (SnowSackItem.snowPerItem(stack.getItem()) > 0) {
            int count = stack.getCount();
            int converted = SnowSackItem.convertItemToSnow(menu.getSnowSack(), stack.getItem(), count);
            int remaining = count - (converted / SnowSackItem.snowPerItem(stack.getItem()));

            // 清空物品堆栈
            stack.setCount(Math.max(remaining, 0));
            
            // 更新菜单中的雪数量显示
            menu.updateSnowAmount();
        }
        // 如果不是雪相关物品，则使用默认行为
        else {
            super.setByPlayer(stack);
        }
    }

    @Override
    public @NotNull ItemStack remove(int amount) {
        // 从雪袋中取出雪并转换为物品
        ItemStack result = SnowSackItem.createSnowItems(menu.getSnowSack(), slotItem, amount);
        
        // 更新菜单中的雪数量显示
        menu.updateSnowAmount();
        
        return result;
    }
    
    // 重写onTake方法，确保取出物品时正确更新雪量
    @Override
    public void onTake(@NotNull Player player, @NotNull ItemStack stack) {
        super.onTake(player, stack);
        // 更新菜单中的雪数量显示
        menu.updateSnowAmount();
    }
    
    @Override
    public void setChanged() {
        super.setChanged();
        // 当槽位发生变化时更新雪数量显示
        menu.updateSnowAmount();
    }

    @Override
    public @NotNull ItemStack safeInsert(ItemStack pStack, int pIncrement) {
        if (pStack.isEmpty() || !this.mayPlace(pStack)) {
            return pStack;
        }
        ItemStack snowSack = menu.getSnowSack();
        if(snowSack.getItem() instanceof SnowSackItem snowSackItem){
            int spaceLeft = snowSackItem.maxSnowAmount() - SnowSackItem.getSnowAmount(snowSack);
            //计算可以放进袋子的最大物品数量
            int itemAmountCanPut = Math.min(pIncrement, Math.min(pStack.getCount(), spaceLeft / SnowSackItem.snowPerItem(pStack.getItem())));
            //将雪放入sack

            int snowAdded = SnowSackItem.addSnow(snowSack, itemAmountCanPut * SnowSackItem.snowPerItem(pStack.getItem()));
            pStack.shrink(snowAdded / SnowSackItem.snowPerItem(pStack.getItem()));
            this.setChanged();
        }
        return pStack;
    }
}