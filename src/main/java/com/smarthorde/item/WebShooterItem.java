package com.smarthorde.item;

import com.smarthorde.registry.ModItems;
import com.smarthorde.system.SymbiotePlayerManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** Craftable Spider-Man Web Shooter (60 charges, reloadable via Radioactive Silk or String):
 *  RMB = swing/zip up to 56 blks, Shift+RMB = hard pin mob for 6.0s! Never breaks at 0/60. */
public class WebShooterItem extends Item {
	public static final int MAX_CHARGES = 60;
	public static final int STRING_REFILL = 15;

	public WebShooterItem(Properties properties) {
		super(properties);
	}

	public static int getRemainingCharges(ItemStack stack) {
		return Math.max(0, MAX_CHARGES - stack.getDamageValue());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			ItemStack stack = player.getItemInHand(hand);
			if (player.getCooldowns().isOnCooldown(stack)) {
				return InteractionResult.FAIL;
			}

			int remaining = getRemainingCharges(stack);
			if (remaining <= 0 && !sp.getAbilities().instabuild) {
				int added = tryReloadFromInventory(sp, stack);
				if (added > 0) {
					int now = getRemainingCharges(stack);
					sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 0.9f, 1.3f);
					sp.sendOverlayMessage(Component.literal("§a[Веб-шутер] Перезаряжен: §f+" + added + " §7(§f" + now + "/" + MAX_CHARGES + "§7)"));
					player.getCooldowns().addCooldown(stack, 12);
					return InteractionResult.SUCCESS;
				}
				sl.playSound(null, sp.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.7f, 1.4f);
				sp.sendOverlayMessage(Component.literal("§c[Веб-шутер] Пусто (0/" + MAX_CHARGES + ")! Нужна §fНить (+15) §cили §fАлая паутина (+60)"));
				player.getCooldowns().addCooldown(stack, 8);
				return InteractionResult.FAIL;
			}

			boolean fired = SymbiotePlayerManager.triggerWebShoot(sl, sp, false);
			player.getCooldowns().addCooldown(stack, 20); // 1.0s visual hotbar cooldown

			if (fired && !sp.getAbilities().instabuild) {
				int nextDamage = Math.min(MAX_CHARGES, stack.getDamageValue() + 1);
				stack.setDamageValue(nextDamage);
				int left = MAX_CHARGES - nextDamage;
				if (left <= 0) {
					sp.sendOverlayMessage(Component.literal("§c[Веб-шутер] 0/" + MAX_CHARGES + " — ПКМ для перезарядки!"));
				} else {
					String color = left > 20 ? "§a" : (left > 10 ? "§e" : "§c");
					sp.sendOverlayMessage(Component.literal("§f[Веб-шутер] " + color + left + "§7/" + MAX_CHARGES));
				}
			}
		}
		return InteractionResult.SUCCESS;
	}

	/** Right-click Radioactive Silk (+60) or String (+15 each) onto the Web Shooter in inventory to reload anytime. */
	@Override
	public boolean overrideOtherStackedOnMe(ItemStack shooter, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
		if (action != ClickAction.SECONDARY || other.isEmpty()) return false;
		int missing = Math.min(MAX_CHARGES, shooter.getDamageValue());
		if (missing <= 0) return false;

		if (other.is(ModItems.RADIOACTIVE_SILK)) {
			other.shrink(1);
			shooter.setDamageValue(0);
			player.playSound(SoundEvents.CROSSBOW_LOADING_END.value(), 0.85f, 1.35f);
			return true;
		}
		if (other.is(Items.STRING)) {
			int needed = (missing + STRING_REFILL - 1) / STRING_REFILL;
			int used = Math.min(other.getCount(), needed);
			int refill = Math.min(missing, used * STRING_REFILL);
			other.shrink(used);
			shooter.setDamageValue(missing - refill);
			player.playSound(SoundEvents.CROSSBOW_LOADING_END.value(), 0.85f, 1.25f);
			return true;
		}
		return false;
	}

	private static int tryReloadFromInventory(ServerPlayer sp, ItemStack shooter) {
		int missing = Math.min(MAX_CHARGES, shooter.getDamageValue());
		if (missing <= 0) return 0;
		Inventory inv = sp.getInventory();

		// 1) Prefer 1x Radioactive Silk for instant full 60/60 refill
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.is(ModItems.RADIOACTIVE_SILK)) {
				s.shrink(1);
				shooter.setDamageValue(0);
				return missing;
			}
		}

		// 2) Otherwise consume Strings (+15 webs each, up to 4 strings)
		int remainingToFill = missing;
		int totalAdded = 0;
		for (int i = 0; i < inv.getContainerSize() && remainingToFill > 0; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.is(Items.STRING)) continue;
			int needHere = (remainingToFill + STRING_REFILL - 1) / STRING_REFILL;
			int used = Math.min(s.getCount(), needHere);
			int add = Math.min(remainingToFill, used * STRING_REFILL);
			s.shrink(used);
			remainingToFill -= add;
			totalAdded += add;
		}
		if (totalAdded > 0) {
			shooter.setDamageValue(Math.max(0, missing - totalAdded));
		}
		return totalAdded;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return true;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.round(13.0f * getRemainingCharges(stack) / (float) MAX_CHARGES);
	}

	@Override
	public int getBarColor(ItemStack stack) {
		int left = getRemainingCharges(stack);
		if (left > 30) return 0x6BE0FF;
		if (left > 10) return 0xFFD447;
		return 0xFF4242;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		int left = getRemainingCharges(stack);
		String color = left > 20 ? "§a" : (left > 10 ? "§e" : "§c");
		tooltip.accept(Component.literal("§7Заряд паутины: " + color + left + "§7/" + MAX_CHARGES));
		tooltip.accept(Component.literal("§8Перезарядка: §fАлая паутина (+60) §8или §fНить (+15)"));
		tooltip.accept(Component.literal("§8ПКМ по пустому шутеру или ПКМ предметом в инвентаре"));
	}
}