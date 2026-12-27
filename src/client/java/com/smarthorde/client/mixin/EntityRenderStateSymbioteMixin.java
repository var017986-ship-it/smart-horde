package com.smarthorde.client.mixin;

import com.smarthorde.client.SymbioteHostState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public class EntityRenderStateSymbioteMixin implements SymbioteHostState {
	@Unique
	private int smarthorde$symbioteHost = -1;

	@Override
	public int smarthorde$getSymbioteHost() {
		return this.smarthorde$symbioteHost;
	}

	@Override
	public void smarthorde$setSymbioteHost(int variant) {
		this.smarthorde$symbioteHost = variant;
	}
}