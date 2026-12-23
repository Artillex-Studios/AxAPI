package com.artillexstudios.axapi.hologram.page;

import com.artillexstudios.axapi.hologram.Hologram;
import com.artillexstudios.axapi.hologram.HologramType;
import com.artillexstudios.axapi.hologram.HologramTypes;
import com.artillexstudios.axapi.hologram.Holograms;
import com.artillexstudios.axapi.nms.NMSHandlers;
import com.artillexstudios.axapi.packetentity.PacketEntity;
import com.artillexstudios.axapi.packetentity.meta.EntityMeta;
import com.artillexstudios.axapi.packetentity.meta.entity.BlockDisplayMeta;
import com.artillexstudios.axapi.packetentity.meta.entity.InteractionMeta;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

public class BlockHologramPage extends HologramPage<BlockData, HologramType<BlockData>> {
    private final PacketEntity blockDisplay;
    private PacketEntity interactEntity;
    private BlockData content;
    private boolean spawned = false;

    public BlockHologramPage(Hologram hologram, boolean firstPage, Location location) {
        super(hologram, firstPage, location);
        this.blockDisplay = NMSHandlers.getNmsHandler().createEntity(EntityType.BLOCK_DISPLAY, this.getLocation());
    }

    @Override
    public void setContent(BlockData content) {
        this.content = content;

        this.create();
        if (this.getClickHandler() != null && this.interactEntity == null) {
            this.interactEntity = NMSHandlers.getNmsHandler().createEntity(EntityType.INTERACTION, this.getLocation());
            InteractionMeta interactionMeta = (InteractionMeta) this.interactEntity.meta();
            interactionMeta.responsive(true);
            if (this.getEntityMetaHandler() != null) {
                this.getEntityMetaHandler().accept(interactionMeta);
            }
            this.interactEntity.onInteract(event -> {
                if (this.getClickHandler() != null) {
                    this.getClickHandler().accept(event);
                }

                this.getHologram().changePage(event.getPlayer(), event.isAttack() ? Hologram.PageChangeDirection.BACK : Hologram.PageChangeDirection.FORWARD);
            });
        }
    }

    private void create() {
        BlockDisplayMeta meta = (BlockDisplayMeta) this.blockDisplay.meta();
        meta.blockData(this.content);
        if (this.getEntityMetaHandler() != null) {
            this.getEntityMetaHandler().accept(meta);
        }

        if (!this.isFirstPage()) {
            this.blockDisplay.setVisibleByDefault(false);
        }

        this.blockDisplay.onInteract(event -> {
            if (this.getClickHandler() != null) {
                this.getClickHandler().accept(event);
            }

            this.getHologram().changePage(event.getPlayer(), event.isAttack() ? Hologram.PageChangeDirection.BACK : Hologram.PageChangeDirection.FORWARD);
        });
    }

    @Override
    public BlockData getContent() {
        return this.content;
    }

    @Override
    public HologramType<BlockData> getType() {
        return HologramTypes.BLOCK;
    }

    @Override
    public boolean containsPlaceholders() {
        return false;
    }

    @Override
    public boolean contentEquals(HologramPage<?, ?> other) {
        if (!(other instanceof BlockHologramPage droppedItemPage)) {
            return false;
        }

        return droppedItemPage.getContent().equals(this.getContent());
    }

    @Override
    public void hide(Player player) {
        this.blockDisplay.hide(player);
    }

    @Override
    public void show(Player player) {
        this.blockDisplay.show(player);
    }

    @Override
    public void teleport(Location location) {
        this.setLocation(location);
        if (this.blockDisplay == null) {
            return;
        }

        this.blockDisplay.teleport(location);
    }

    @Override
    public void remove() {
        if (this.blockDisplay == null) {
            return;
        }

        this.spawned = false;
        Holograms.remove(this.blockDisplay.id());
        if (this.interactEntity != null) {
            Holograms.remove(this.interactEntity.id());
            this.interactEntity.remove();
        }
        this.blockDisplay.remove();
    }

    @Override
    public void update() {
        if (this.blockDisplay == null) {
            return;
        }

        this.blockDisplay.update();
    }

    @Override
    public EntityMeta getEntityMeta() {
        return this.blockDisplay.meta();
    }

    @Override
    public synchronized boolean spawn() {
        if (this.spawned) {
            return false;
        }

        Holograms.put(this.blockDisplay.id(), this);
        this.blockDisplay.spawn();
        if (this.interactEntity != null) {
            Holograms.put(this.interactEntity.id(), this);
            this.interactEntity.spawn();
        }
        this.spawned = true;
        return true;
    }
}
