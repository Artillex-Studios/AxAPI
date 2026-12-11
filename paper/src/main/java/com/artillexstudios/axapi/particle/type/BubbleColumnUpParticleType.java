package com.artillexstudios.axapi.particle.type;

import com.artillexstudios.axapi.packet.FriendlyByteBuf;
import com.artillexstudios.axapi.particle.ParticleType;
import com.artillexstudios.axapi.particle.option.BubbleColumnUpParticleOption;

public final class BubbleColumnUpParticleType implements ParticleType<BubbleColumnUpParticleOption> {

    @Override
    public void write(BubbleColumnUpParticleOption data, FriendlyByteBuf buf) {
        buf.writeFloat(data.popChance());
    }

    @Override
    public BubbleColumnUpParticleOption read(FriendlyByteBuf buf) {
        return new BubbleColumnUpParticleOption(buf.readFloat());
    }
}
