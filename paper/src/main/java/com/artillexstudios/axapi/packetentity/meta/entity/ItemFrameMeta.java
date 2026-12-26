package com.artillexstudios.axapi.packetentity.meta.entity;

import com.artillexstudios.axapi.items.WrappedItemStack;
import com.artillexstudios.axapi.packetentity.meta.EntityMeta;
import com.artillexstudios.axapi.packetentity.meta.Metadata;
import com.artillexstudios.axapi.packetentity.meta.serializer.Accessors;
import com.artillexstudios.axapi.utils.Direction;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public class ItemFrameMeta extends EntityMeta {

    public ItemFrameMeta(Metadata metadata) {
        super(metadata);
    }

    public void direction(Direction direction) {
        this.metadata.set(Accessors.ITEM_FRAME_DIRECTION, direction);
    }

    public Direction direction() {
        return this.metadata.get(Accessors.ITEM_FRAME_DIRECTION);
    }

    public void itemStack(WrappedItemStack stack) {
        this.metadata.set(Accessors.ITEM_FRAME_SLOT, stack);
    }

    public WrappedItemStack itemStack() {
        return this.metadata.get(Accessors.ITEM_FRAME_SLOT);
    }

    public void rotation(int rotation) {
        this.metadata.set(Accessors.ITEM_FRAME_ROTATION, rotation);
    }

    public int rotation() {
        return this.metadata.get(Accessors.ITEM_FRAME_ROTATION);
    }

    @Override
    protected void defineDefaults() {
        this.metadata.define(Accessors.ITEM_FRAME_DIRECTION, Direction.SOUTH);
        this.metadata.define(Accessors.ITEM_FRAME_SLOT, WrappedItemStack.wrap(new ItemStack(Material.AIR)));
        this.metadata.define(Accessors.ITEM_FRAME_ROTATION, 0);
    }
}
