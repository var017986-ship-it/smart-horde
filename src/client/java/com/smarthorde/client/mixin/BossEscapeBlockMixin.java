package com.smarthorde.client.mixin;

import com.smarthorde.entity.boss.AncientBuilderEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class BossEscapeBlockMixin extends Screen {
	@Shadow
	private Button disconnectButton;

	@Unique
	private static int smarthorde$attemptIndex = 0;

	@Unique
	private static final String[] SMARTHORDE_TAUNTS = {
			"§4§lТы отсюда не выйдешь...",
			"§4§lОт Древнего Строителя не сбежать.",
			"§4§lВыход закрыт, пока он жив."
	};

	protected BossEscapeBlockMixin(Component title) {
		super(title);
	}

	@Unique
	private boolean smarthorde$isFightingBoss() {
		Minecraft client = this.minecraft;
		if (client == null || client.player == null || client.level == null) {
			return false;
		}
		return !client.level.getEntitiesOfClass(
				AncientBuilderEntity.class,
				client.player.getBoundingBox().inflate(56.0),
				boss -> boss.isAlive() && !boss.isNoAi()
		).isEmpty();
	}

	@Inject(method = "createPauseMenu", at = @At("TAIL"))
	private void smarthorde$renameExitButtonDuringBoss(CallbackInfo ci) {
		if (this.disconnectButton != null && smarthorde$isFightingBoss()) {
			this.disconnectButton.setMessage(Component.literal("§c§lВыход заблокирован"));
		}
	}

	@Inject(method = "lambda$createPauseMenu$10", at = @At("HEAD"), cancellable = true)
	private void smarthorde$blockDisconnectDuringBoss(Button button, CallbackInfo ci) {
		if (!smarthorde$isFightingBoss()) {
			return;
		}
		Minecraft client = this.minecraft;
		if (client != null && client.player != null) {
			String taunt = SMARTHORDE_TAUNTS[smarthorde$attemptIndex++ % SMARTHORDE_TAUNTS.length];
			client.player.playSound(SoundEvents.WARDEN_SONIC_BOOM, 1.4f, 0.52f);
			client.player.sendOverlayMessage(Component.literal(taunt));
			client.player.sendSystemMessage(Component.literal(taunt));
			this.onClose();
		}
		ci.cancel();
	}
}
