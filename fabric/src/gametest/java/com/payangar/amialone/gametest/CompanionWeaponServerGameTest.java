package com.payangar.amialone.gametest;

import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionInventory;
import com.payangar.amialone.companion.Companions;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** The companion's attack on the server: bare-handed, and with its designated weapons. */
public class CompanionWeaponServerGameTest {
    /** Enough ticks for the companion to tick once at least: it applies its weapon's modifiers then. */
    private static final int TICKS = 2;

    /** Bare-handed, a player's attack: 1 damage, 4 attacks a second. */
    @GameTest
    public void attacksBareHandedAsAPlayer(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        helper.startSequence()
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 1.0, 4.0, "bare-handed"))
                .thenSucceed();
    }

    /**
     * The primary weapon applies its modifiers as a main hand item: a diamond sword gives 1 + 6
     * damage and 4 - 2.4 attack speed, as on a player. Taking it out restores the bare hand.
     */
    @GameTest
    public void primaryWeaponGivesItsAttack(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        helper.startSequence()
                .thenExecute(() -> command(helper, companion, "item replace entity %s container.36 with diamond_sword"))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 7.0, 1.6, "a diamond sword put in by /item"))
                .thenExecute(() -> primary(companion, ItemStack.EMPTY))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 1.0, 4.0, "the sword taken out"))
                .thenSucceed();
    }

    /** The secondary weapon slot changes nothing, a sword in it included. */
    @GameTest
    public void secondaryWeaponChangesNothing(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        helper.startSequence()
                .thenExecute(() -> companion.inventory()
                        .setItem(CompanionInventory.SECONDARY_WEAPON, new ItemStack(Items.DIAMOND_SWORD)))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 1.0, 4.0, "a sword in the secondary slot"))
                .thenSucceed();
    }

    /** A shield, a bow or a crossbow as the primary weapon: no attack modifier, the bare hand's attack. */
    @GameTest
    public void primaryWithoutAttackModifiersChangesNothing(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        GameTestSequence sequence = helper.startSequence();
        for (Item item : List.of(Items.SHIELD, Items.BOW, Items.CROSSBOW)) {
            sequence.thenExecute(() -> primary(companion, new ItemStack(item)))
                    .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 1.0, 4.0, "a primary " + item));
        }
        sequence.thenSucceed();
    }

    /**
     * The primary weapon's modifiers count while the main hand is empty only: an item in hand counts
     * instead, through vanilla's equipment path, never both; an item without modifiers too.
     */
    @GameTest
    public void mainHandItemReplacesThePrimaryWeapon(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        helper.startSequence()
                .thenExecute(() -> primary(companion, new ItemStack(Items.DIAMOND_SWORD)))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 7.0, 1.6, "the primary sword, hand empty"))
                .thenExecute(() -> companion.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD)))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 7.0, 1.6, "a sword in hand too"))
                .thenExecute(() -> companion.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 7.0, 1.6, "the hand emptied"))
                .thenExecute(() -> command(helper, companion, "item replace entity %s weapon.mainhand with apple"))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 1.0, 4.0, "an apple in hand"))
                .thenExecute(() -> companion.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD)))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 6.0, 1.6, "an iron sword in hand"))
                .thenExecute(() -> companion.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY))
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, companion, 7.0, 1.6, "the hand emptied again"))
                .thenSucceed();
    }

    /**
     * The modifiers are transient, as vanilla's equipment ones: the save keeps the weapon, and the
     * loaded companion applies its modifiers again.
     */
    @GameTest
    public void primaryWeaponAttackSurvivesSaving(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        Companion[] loaded = new Companion[1];
        helper.startSequence()
                .thenExecute(() -> primary(companion, new ItemStack(Items.DIAMOND_SWORD)))
                .thenExecuteAfter(TICKS, () -> {
                    assertAttack(helper, companion, 7.0, 1.6, "before saving");
                    // The save a chunk writes for its entities, then the load that brings them back.
                    TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                    helper.assertTrue(companion.save(output), "the companion is not saved with its chunk");
                    companion.discard();
                    Entity entity = EntityType.loadEntityRecursive(
                            TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()),
                            level,
                            EntitySpawnReason.LOAD,
                            e -> e);
                    helper.assertTrue(entity instanceof Companion, "the save did not load back as a companion: " + entity);
                    loaded[0] = (Companion) entity;
                    level.addFreshEntity(loaded[0]);
                })
                .thenExecuteAfter(TICKS, () -> assertAttack(helper, loaded[0], 7.0, 1.6, "after loading"))
                .thenExecute(() -> loaded[0].discard())
                .thenSucceed();
    }

    private static void assertAttack(GameTestHelper helper, Companion companion, double damage, double speed, String when) {
        double actualDamage = companion.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double actualSpeed = companion.getAttributeValue(Attributes.ATTACK_SPEED);
        helper.assertTrue(
                Math.abs(actualDamage - damage) < 1.0E-6 && Math.abs(actualSpeed - speed) < 1.0E-6,
                "attack damage " + actualDamage + " and speed " + actualSpeed + " with " + when
                        + ", expected " + damage + " and " + speed);
    }

    private static void primary(Companion companion, ItemStack stack) {
        companion.inventory().setItem(CompanionInventory.PRIMARY_WEAPON, stack);
    }

    /** Runs {@code command}, its {@code %s} replaced by the companion's UUID. */
    private static void command(GameTestHelper helper, Companion companion, String command) {
        MinecraftServer server = helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command.formatted(companion.getStringUUID()));
    }
}
