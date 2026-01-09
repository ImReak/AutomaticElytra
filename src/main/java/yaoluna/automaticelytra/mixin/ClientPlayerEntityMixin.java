package yaoluna.automaticelytra.mixin;


import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public class ClientPlayerEntityMixin {

    private boolean jumpWasDown = false;
    private boolean jumpPressedThisTick = false;
    private int swappedSlotId = -1;
    private static final int CHEST_ARMOR_INV_INDEX = 38;

    @Inject(method = "tickMovement", at = @At("TAIL"))
    private void onTickMovement(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerInteractionManager im = client.interactionManager;

        if (client.player == null || im == null || player.currentScreenHandler != player.playerScreenHandler) {
            return;
        }

        boolean jumpDown = client.options.jumpKey.isPressed();
        jumpPressedThisTick = jumpDown && !jumpWasDown;
        jumpWasDown = jumpDown;

        if (shouldRestore(player)) {
            tryRestore(player, im);
            return;
        }
        if (shouldDeploy(player)) {
            tryDeploy(player, im);
        }
    }

    private boolean shouldDeploy(ClientPlayerEntity player) {
        return jumpPressedThisTick
                && swappedSlotId == -1
                && !player.isOnGround()
                && player.getVelocity().y < -0.01
                && !player.isTouchingWater()
                && player.getEquippedStack(EquipmentSlot.CHEST).getItem() != Items.ELYTRA
                && !player.hasStatusEffect(StatusEffects.LEVITATION)
                && !player.hasStatusEffect(StatusEffects.SLOW_FALLING);
    }

    private boolean shouldRestore(ClientPlayerEntity player) {
        return swappedSlotId != -1 && (player.isOnGround() || player.isTouchingWater());
    }

    private void tryDeploy(ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        ScreenHandler sh = player.playerScreenHandler;

        int chestSlotId = findSlotIdByInventoryIndex(sh, player, CHEST_ARMOR_INV_INDEX);
        if (chestSlotId == -1) return;
        int elytraSlotId = findFirstElytraSlotId(sh, player);
        if (elytraSlotId == -1) return;

        swappedSlotId = elytraSlotId;
        click(im, sh.syncId, elytraSlotId);
        click(im, sh.syncId, chestSlotId);
        click(im, sh.syncId, elytraSlotId);

        player.networkHandler.sendPacket(
                new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING)
        );
    }

    private void tryRestore(ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        ScreenHandler sh = player.playerScreenHandler;

        int chestSlotId = findSlotIdByInventoryIndex(sh, player, CHEST_ARMOR_INV_INDEX);
        if (chestSlotId == -1) {
            swappedSlotId = -1;
            return;
        }

        int backSlotId = swappedSlotId;
        click(im, sh.syncId, backSlotId);
        click(im, sh.syncId, chestSlotId);
        click(im, sh.syncId, backSlotId);

        swappedSlotId = -1;
    }

    private void click(ClientPlayerInteractionManager im, int syncId, int slotId) {
        im.clickSlot(syncId, slotId, 0, SlotActionType.PICKUP, MinecraftClient.getInstance().player);
    }

    private int findSlotIdByInventoryIndex(ScreenHandler sh, ClientPlayerEntity player, int invIndex) {
        for (int slotId = 0; slotId < sh.slots.size(); slotId++) {
            Slot s = sh.slots.get(slotId);
            if (s.inventory == player.getInventory() && s.getIndex() == invIndex) {
                return slotId;
            }
        }
        return -1;
    }

    private int findFirstElytraSlotId(ScreenHandler sh, ClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return -1;

        RegistryEntry<Enchantment> bindingCurse =
                client.world.getRegistryManager().getEntryOrThrow(Enchantments.BINDING_CURSE);

        for (int slotId = 0; slotId < sh.slots.size(); slotId++) {
            Slot s = sh.slots.get(slotId);
            if (s.inventory != player.getInventory()) continue;
            int idx = s.getIndex();
            if ((idx < 0 || idx > 35) && idx != 40) continue;
            ItemStack st = s.getStack();
            if (st.isEmpty() || st.getItem() != Items.ELYTRA) continue;
            ItemEnchantmentsComponent ench = st.get(DataComponentTypes.ENCHANTMENTS);
            if (ench != null && ench.getLevel(bindingCurse) > 0) continue;
            return slotId;
        }
        return -1;
    }
}
