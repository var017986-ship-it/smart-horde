package com.smarthorde.client.renderer;

import com.smarthorde.entity.meme.DoppelgangerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import java.util.Optional;
import java.util.UUID;

/**
 * Renders the Doppelganger wearing the exact skin of the targeted player!
 */
public class DoppelgangerRenderer extends MobRenderer<DoppelgangerEntity, AvatarRenderState, PlayerModel> {
	public DoppelgangerRenderer(EntityRendererProvider.Context context) {
		super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
	}

	@Override
	public AvatarRenderState createRenderState() {
		return new AvatarRenderState();
	}

	@Override
	public void extractRenderState(DoppelgangerEntity entity, AvatarRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Minecraft mc = Minecraft.getInstance();
		Optional<UUID> uuidOpt = entity.getMimicUuid();
		Player mimic = null;
		if (mc.level != null && uuidOpt.isPresent()) {
			mimic = mc.level.getPlayerByUUID(uuidOpt.get());
		}
		if (mimic == null) {
			mimic = mc.player;
		}
		if (mimic instanceof AbstractClientPlayer acp) {
			state.skin = acp.getSkin();
		} else {
			state.skin = DefaultPlayerSkin.getDefaultSkin();
		}
	}

	@Override
	public Identifier getTextureLocation(AvatarRenderState state) {
		return state.skin != null ? state.skin.body().texturePath() : DefaultPlayerSkin.getDefaultTexture();
	}
}
