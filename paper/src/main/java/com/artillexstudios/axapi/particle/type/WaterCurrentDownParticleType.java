package com.artillexstudios.axapi.particle.type;

import com.artillexstudios.axapi.packet.FriendlyByteBuf;
import com.artillexstudios.axapi.particle.ParticleType;
import com.artillexstudios.axapi.particle.option.WaterCurrentDownParticleOption;

public final class WaterCurrentDownParticleType implements ParticleType<WaterCurrentDownParticleOption> {

    @Override
    public void write(WaterCurrentDownParticleOption data, FriendlyByteBuf buf) {
        buf.writeFloat(data.radius());
    }

    @Override
    public WaterCurrentDownParticleOption read(FriendlyByteBuf buf) {
        return new WaterCurrentDownParticleOption(buf.readFloat());
    }
}
