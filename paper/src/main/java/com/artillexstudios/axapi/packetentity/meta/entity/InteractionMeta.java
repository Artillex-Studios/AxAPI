package com.artillexstudios.axapi.packetentity.meta.entity;

import com.artillexstudios.axapi.packetentity.meta.EntityMeta;
import com.artillexstudios.axapi.packetentity.meta.Metadata;
import com.artillexstudios.axapi.packetentity.meta.serializer.Accessors;

public class InteractionMeta extends EntityMeta {

    public InteractionMeta(Metadata metadata) {
        super(metadata);
    }

    public void width(float width) {
        this.metadata.set(Accessors.INTERACT_WIDTH, width);
    }

    public float width() {
        return this.metadata.get(Accessors.INTERACT_WIDTH);
    }

    public void height(float height) {
        this.metadata.set(Accessors.INTERACT_HEIGHT, height);
    }

    public float height() {
        return this.metadata.get(Accessors.INTERACT_HEIGHT);
    }

    public void responsive(boolean responsive) {
        this.metadata.set(Accessors.INTERACT_RESPONSIVE, responsive);
    }

    public boolean responsive() {
        return this.metadata.get(Accessors.INTERACT_RESPONSIVE);
    }

    @Override
    protected void defineDefaults() {
        this.metadata.define(Accessors.INTERACT_WIDTH, 1.0f);
        this.metadata.define(Accessors.HEIGHT, 1.0f);
        this.metadata.define(Accessors.INTERACT_RESPONSIVE, false);
    }
}
