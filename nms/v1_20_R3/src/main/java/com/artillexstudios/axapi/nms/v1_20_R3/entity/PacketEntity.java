package com.artillexstudios.axapi.nms.v1_20_R3.entity;

import com.artillexstudios.axapi.AxPlugin;
import com.artillexstudios.axapi.collections.RawReferenceOpenHashSet;
import com.artillexstudios.axapi.events.PacketEntityInteractEvent;
import com.artillexstudios.axapi.hologram.Holograms;
import com.artillexstudios.axapi.hologram.page.HologramPage;
import com.artillexstudios.axapi.hologram.page.LineData;
import com.artillexstudios.axapi.hologram.page.TextDisplayHologramPage;
import com.artillexstudios.axapi.items.WrappedItemStack;
import com.artillexstudios.axapi.nms.v1_20_R3.wrapper.ServerWrapper;
import com.artillexstudios.axapi.nms.wrapper.ServerPlayerWrapper;
import com.artillexstudios.axapi.packetentity.meta.EntityMeta;
import com.artillexstudios.axapi.packetentity.meta.EntityMetaFactory;
import com.artillexstudios.axapi.packetentity.meta.Metadata;
import com.artillexstudios.axapi.packetentity.tracker.EntityTracker;
import com.artillexstudios.axapi.placeholders.PaperPlaceholderHandler;
import com.artillexstudios.axapi.placeholders.PlaceholderParameters;
import com.artillexstudios.axapi.utils.ComponentSerializer;
import com.artillexstudios.axapi.utils.EquipmentSlot;
import com.artillexstudios.axapi.utils.RandomStringGenerator;
import com.google.common.base.Preconditions;
import com.google.common.collect.Lists;
import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Pair;
import io.netty.buffer.Unpooled;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.protocol.game.VecDeltaCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R3.entity.CraftPlayer;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public class PacketEntity implements com.artillexstudios.axapi.packetentity.PacketEntity {
    private final int id;
    private final EntityMeta meta;
    private final net.minecraft.world.entity.EntityType<?> type;
    private final VecDeltaCodec codec = new VecDeltaCodec();
    private final Set<Player> invertedVisibilityEntities = Collections.newSetFromMap(new WeakHashMap<>());
    private final NonNullList<ItemStack> handSlots;
    private final NonNullList<ItemStack> armorSlots;
    private final UUID uuid = UUID.randomUUID();
    private volatile Location location;
    private Location nextLocation;
    private volatile EntityTracker.TrackedEntity tracker;
    private List<SynchedEntityData.DataValue<?>> trackedValues;
    private Vec3 vec3;
    private volatile boolean shouldTeleport = false;
    private volatile boolean itemDirty = false;
    private boolean visibleByDefault = true;
    private int riddenEntityId = -1;
    private Consumer<PacketEntityInteractEvent> interactConsumer;
    private boolean hasInvertedVisibility = false;
    private float yHeadRot = 0;
    private int viewDistanceSquared = 32 * 32;

    public PacketEntity(EntityType entityType, Location location) {
        this.id = ServerWrapper.INSTANCE.nextEntityId();
        this.type = net.minecraft.world.entity.EntityType.byString(entityType.getName()).orElse(net.minecraft.world.entity.EntityType.ARMOR_STAND);
        this.meta = EntityMetaFactory.getForType(entityType);
        this.location = location;
        this.handSlots = NonNullList.withSize(2, ItemStack.EMPTY);
        this.armorSlots = NonNullList.withSize(4, ItemStack.EMPTY);
    }

    private static List<SynchedEntityData.DataValue<?>> transform(List<Metadata.DataItem<?>> toTransform) {
        List<SynchedEntityData.DataValue<?>> dataValues = null;

        if (toTransform != null) {
            dataValues = new ArrayList<>(toTransform.size());

            for (Metadata.DataItem<?> dataItem : toTransform) {
                Serializers.Transformer<?> transformer = Serializers.transformer(dataItem.serializer());

                dataValues.add(new SynchedEntityData.DataValue<>(dataItem.id(), (EntityDataSerializer<Object>) transformer.serializer(), transformer.transform(dataItem.getValue())));
            }
        }

        return dataValues;
    }

    private static ClientboundAddEntityPacket getAddEntityPacket(PacketEntity entity) {
        return new ClientboundAddEntityPacket(entity.id(), entity.getUUID(), entity.location().getX(), entity.location().getY(), entity.location().getZ(), entity.location().getPitch(), entity.location().getYaw(), entity.type, 1, Vec3.ZERO, 0);
    }

    @Override
    public void teleport(Location location) {
        Preconditions.checkNotNull(location, "Can't teleport a packetentity to a null location!");
        synchronized (this.codec) {
            Location current = this.location;
            if (location.getX() == this.vec3.x() && location.getY() == this.vec3.y() && location.getZ() == this.vec3.z() && current.getYaw() == location.getYaw() && current.getPitch() == location.getPitch()) {
                return;
            }

            this.nextLocation = location;
            this.shouldTeleport = true;
        }
    }

    @Override
    public UUID getUUID() {
        return this.uuid;
    }

    @Override
    public Location location() {
        return this.location;
    }

    @Override
    public EntityMeta meta() {
        return this.meta;
    }

    @Override
    public int id() {
        return this.id;
    }

    @Override
    public int viewDistanceSquared() {
        return this.viewDistanceSquared;
    }

    @Override
    public void viewDistance(int blocks) {
        this.viewDistanceSquared = blocks * blocks;
    }

    @Override
    public void spawn() {
        this.meta.metadata().markNotDirty();
        this.trackedValues = transform(this.meta.metadata().getNonDefaultValues());

        AxPlugin.getPlugin(AxPlugin.class).tracker.addEntity(this);
    }

    @Override
    public void hide(Player player) {
        if (this.visibleByDefault) {
            this.invertedVisibilityEntities.add(player);
            this.hasInvertedVisibility = true;
        } else {
            this.invertedVisibilityEntities.remove(player);

            if (this.invertedVisibilityEntities.isEmpty()) {
                this.hasInvertedVisibility = false;
            }
        }
    }

    @Override
    public void show(Player player) {
        if (this.visibleByDefault) {
            this.invertedVisibilityEntities.remove(player);

            if (this.invertedVisibilityEntities.isEmpty()) {
                this.hasInvertedVisibility = false;
            }
        } else {
            this.invertedVisibilityEntities.add(player);
            this.hasInvertedVisibility = true;
        }
    }

    @Override
    public void setVisibleByDefault(boolean visible) {
        this.visibleByDefault = visible;
    }

    @Override
    public void setItem(EquipmentSlot slot, WrappedItemStack item) {
        if (slot.getType() == EquipmentSlot.Type.HAND) {
            this.handSlots.set(slot.getIndex(), item == null ? ItemStack.EMPTY : ((com.artillexstudios.axapi.nms.v1_20_R3.items.WrappedItemStack) item).itemStack);
        } else {
            this.armorSlots.set(slot.getIndex(), item == null ? ItemStack.EMPTY : ((com.artillexstudios.axapi.nms.v1_20_R3.items.WrappedItemStack) item).itemStack);
        }

        this.itemDirty = true;
    }

    @Override
    public WrappedItemStack getItem(EquipmentSlot slot) {
        return new com.artillexstudios.axapi.nms.v1_20_R3.items.WrappedItemStack(slot.getType() == EquipmentSlot.Type.ARMOR ? this.armorSlots.get(slot.getIndex()) : this.handSlots.get(slot.getIndex()));
    }

    @Override
    public void sendChanges() {
        List<Metadata.DataItem<?>> items = this.meta.metadata().packDirty();
        if (items != null) {
            List<SynchedEntityData.DataValue<?>> dirty = transform(items);
            this.trackedValues = transform(this.meta.metadata().getNonDefaultValues());

            HologramPage<?, ?> page = Holograms.byId(this.id);
            if (page == null || !page.containsPlaceholders()) {
                this.tracker.broadcast(new ClientboundSetEntityDataPacket(this.id, dirty));
            } else {
                PlaceholderParameters parameters = new PlaceholderParameters();
                parameters.merge(page.getParameters());
                for (Object player : RawReferenceOpenHashSet.rawSet(this.tracker.seenBy)) {
                    if (player == null) {
                        continue;
                    }

                    ServerPlayerWrapper wrapper = ServerPlayerWrapper.wrap(player);
                    parameters.withParameter(Player.class, wrapper.wrapped());
                    wrapper.sendPacket(new ClientboundSetEntityDataPacket(this.id, this.translate(parameters, page, dirty)));
                }
            }
        }

        if (this.itemDirty) {
            this.itemDirty = false;
            List<Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> equipments = Lists.newArrayList();
            for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                ItemStack item = getItemBySlot(slot);

                if (item != null && !item.isEmpty()) {
                    ItemStack sanitised = item.copy();
                    equipments.add(Pair.of(slot, sanitised));
                } else {
                    equipments.add(Pair.of(slot, ItemStack.EMPTY));
                }
            }

            if (!equipments.isEmpty()) {
                this.tracker.broadcast(new ClientboundSetEquipmentPacket(this.id, equipments));
            }
        }

        if (this.shouldTeleport) {
            synchronized (this.codec) {
                this.shouldTeleport = false;
                if (this.nextLocation == null) {
                    return;
                }

                Vec3 vec3 = new Vec3(this.nextLocation.getX(), this.nextLocation.getY(), this.nextLocation.getZ());
                long k = this.codec.encodeX(vec3);
                long l = this.codec.encodeY(vec3);
                long i1 = this.codec.encodeZ(vec3);
                boolean flag6 = k < -32768L || k > 32767L || l < -32768L || l > 32767L || i1 < -32768L || i1 > 32767L;

                if (!flag6) {
                    Vec3 decode = this.codec.decode(k, l, i1);
                    this.codec.setBase(decode);
                    vec3 = decode;
                    this.tracker.broadcast(new ClientboundMoveEntityPacket.PosRot(this.id, (short) (k), (short) (l), (short) (i1), (byte) ((int) (nextLocation.getYaw() * 256.0F / 360.0F)), (byte) ((int) (nextLocation.getPitch() * 256.0F / 360.0F)), true));
                } else {
                    this.codec.setBase(vec3);
                    FriendlyByteBuf byteBuf = new FriendlyByteBuf(Unpooled.buffer());
                    byteBuf.writeVarInt(this.id);
                    byteBuf.writeDouble(this.location.getX());
                    byteBuf.writeDouble(this.location.getY());
                    byteBuf.writeDouble(this.location.getZ());
                    byteBuf.writeByte((byte) ((int) (this.location.getYaw() * 256.0F / 360.0F)));
                    byteBuf.writeByte((byte) ((int) (this.location.getPitch() * 256.0F / 360.0F)));
                    byteBuf.writeBoolean(true);

                    this.tracker.broadcast(new ClientboundTeleportEntityPacket(byteBuf));
                    byteBuf.release();
                }

                this.location = this.nextLocation;
                this.vec3 = vec3;
                this.nextLocation = null;
            }
        }
    }

    @Override
    public void removePairing(Player player) {
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        if (this.type == net.minecraft.world.entity.EntityType.PLAYER) {
            serverPlayer.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.uuid)));
        }

        serverPlayer.connection.send(new ClientboundRemoveEntitiesPacket(this.id));
    }

    @Override
    public void addPairing(Player player) {
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        ArrayList<Packet<ClientGamePacketListener>> list = new ArrayList<>();

        if (this.type == net.minecraft.world.entity.EntityType.PLAYER) {
            String name = RandomStringGenerator.lowercase().generate(15);
            list.add(new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED), new ClientboundPlayerInfoUpdatePacket.Entry(this.uuid, new GameProfile(this.uuid, name), true, 0, GameType.SURVIVAL, ComponentSerializer.INSTANCE.toVanilla(net.kyori.adventure.text.Component.text(RandomStringGenerator.lowercase().generate(15))), null)));
        }

        list.add(getAddEntityPacket(this));

        if (this.trackedValues != null) {
            HologramPage<?, ?> page = Holograms.byId(this.id);
            if (page == null || !page.containsPlaceholders()) {
                list.add(new ClientboundSetEntityDataPacket(this.id, this.trackedValues));
            } else {
                list.add(new ClientboundSetEntityDataPacket(this.id, this.translate(new PlaceholderParameters().merge(page.getParameters())
                        .withParameter(Player.class, player), page, this.trackedValues)));
            }
        }

        List<Pair<net.minecraft.world.entity.EquipmentSlot, ItemStack>> equipments = Lists.newArrayList();
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            var item = getItemBySlot(slot);

            if (item != null && !item.isEmpty()) {
                var sanitised = item.copy();
                equipments.add(Pair.of(slot, sanitised));
            }
        }

        if (!equipments.isEmpty()) {
            list.add(new ClientboundSetEquipmentPacket(this.id, equipments));
        }

        if (this.riddenEntityId != -1) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeVarInt(this.riddenEntityId);
            buf.writeVarIntArray(new int[]{this.id});
            list.add(new ClientboundSetPassengersPacket(buf));
            buf.release();
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(this.id);
        buf.writeByte((byte) Mth.floor(this.yHeadRot * 256.0F / 360.0F));
        list.add(new ClientboundRotateHeadPacket(buf));
        buf.release();

        serverPlayer.connection.send(new ClientboundBundlePacket(list));
    }

    // TODO: Reimplement predicates here
    @Override
    public boolean canSee(Player player) {
        if (!this.hasInvertedVisibility) {
            return this.visibleByDefault;
        }

        return this.visibleByDefault ^ this.invertedVisibilityEntities.contains(player);
    }

    @Override
    public void remove() {
        AxPlugin.getPlugin(AxPlugin.class).tracker.removeEntity(this);
    }

    @Override
    public void onInteract(Consumer<PacketEntityInteractEvent> event) {
        this.interactConsumer = event;
    }

    @Override
    public void callInteract(PacketEntityInteractEvent event) {
        if (this.interactConsumer != null) {
            this.interactConsumer.accept(event);
        }
    }

    @Override
    public void ride(int entityId) {
        this.unRide(this.riddenEntityId);
        this.riddenEntityId = entityId;
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(this.riddenEntityId);
        buf.writeVarIntArray(new int[]{this.id});
        this.tracker.broadcast(new ClientboundSetPassengersPacket(buf));
        buf.release();
    }

    @Override
    public void unRide(int entityId) {
        if (this.riddenEntityId == -1) {
            return;
        }

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(this.riddenEntityId);
        buf.writeVarIntArray(new int[0]);
        this.tracker.broadcast(new ClientboundSetPassengersPacket(buf));
        buf.release();
        this.riddenEntityId = -1;
    }

    @Override
    public int riddenEntity() {
        return this.riddenEntityId;
    }

    @Override
    public void rotate(float yaw, float pitch) {
        this.location.setYaw(yaw);
        this.location.setPitch(pitch);

        this.tracker.broadcast(new ClientboundMoveEntityPacket.Rot(this.id, (byte) Mth.floor(yaw * 256.0F / 360.0F), (byte) Mth.floor(pitch * 256.0F / 360.0F), true));
    }

    @Override
    public void rotateHead(float yaw) {
        this.yHeadRot = yaw;

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(this.id);
        buf.writeByte((byte) Mth.floor(yaw * 256.0F / 360.0F));
        ClientboundRotateHeadPacket packet = new ClientboundRotateHeadPacket(buf);
        this.tracker.broadcast(packet);
        buf.release();
    }

    @Override
    public void update() {
        List<SynchedEntityData.DataValue<?>> transformed = transform(this.meta.metadata().packForNameUpdate());

        HologramPage<?, ?> page = Holograms.byId(this.id);
        if (page == null || this.tracker == null || !page.containsPlaceholders()) {
            return;
        }

        PlaceholderParameters parameters = new PlaceholderParameters();
        parameters.merge(page.getParameters());
        for (Object player : RawReferenceOpenHashSet.rawSet(this.tracker.seenBy)) {
            if (player == null) {
                continue;
            }

            ServerPlayerWrapper wrapper = ServerPlayerWrapper.wrap(player);
            parameters.withParameter(Player.class, wrapper.wrapped());
            wrapper.sendPacket(new ClientboundSetEntityDataPacket(this.id, this.translate(parameters, page, transformed)));
        }
    }

    private List<SynchedEntityData.DataValue<?>> translate(PlaceholderParameters parameters, HologramPage<?, ?> page, List<SynchedEntityData.DataValue<?>> values) {
        if (!page.containsPlaceholders()) {
            return values;
        }

        List<SynchedEntityData.DataValue<?>> dataValues = new ArrayList<>(values);
        ListIterator<SynchedEntityData.DataValue<?>> iterator = dataValues.listIterator();
        while (iterator.hasNext()) {
            SynchedEntityData.DataValue<?> value = iterator.next();

            if (value.id() == 23 && page instanceof TextDisplayHologramPage textPage) {
                MutableComponent components = MutableComponent.create(PlainTextContents.EMPTY);
                for (LineData lineData : textPage.getData()) {
                    if (!lineData.containsPlaceholders()) {
                        components.append((Component) lineData.component());
                    } else {
                        String parsed = PaperPlaceholderHandler.parseWithPlaceholderAPI(lineData.content(), parameters);
                        components.append((Component) placeholderFormatCache.get(parsed));
                    }
                }

                iterator.remove();
                iterator.add(new SynchedEntityData.DataValue<>(value.id(), (EntityDataSerializer<Object>) value.serializer(), components));
                break;
            }
        }

        return dataValues;
    }

    private ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot.getType()) {
            case ARMOR -> this.armorSlots.get(slot.getIndex());
            case HAND -> this.handSlots.get(slot.getIndex());
        };
    }
}
