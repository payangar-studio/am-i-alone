package com.payangar.amialone.gametest;

import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.CompanionInventory;
import com.payangar.amialone.companion.Companions;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.UpdateInterval;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The companion as a mob on the server: none of {@code Mob}'s data reaches a client, and the
 * defaults {@code Mob} brings are neutralised (despawning, death loot, lead, dispensers), so that it
 * behaves in game as it did before it was one; a save written before then loads.
 */
public class CompanionEntityServerGameTest {
    /**
     * With every {@code Mob} flag set, neither packet that carries synched data holds an id from
     * {@link Companion#SHARED_DATA_IDS} on, while the ids below it, {@code Entity}'s and {@code
     * LivingEntity}'s, all go through. The flags are the first id past the boundary, which shows it
     * sits where {@code Mob}'s data starts.
     */
    @GameTest
    public void sendsNoMobDataToClients(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        List<ClientboundSetEntityDataPacket> dirty = new ArrayList<>();
        ServerEntity tracked = new ServerEntity(
                helper.getLevel(), companion, UpdateInterval.periodic(2), true, new CapturingSynchronizer(dirty));
        // What was set until now is not part of the update below.
        companion.getEntityData().packDirty();
        Map<Integer, Object> before = values(companion.getEntityData().getNonDefaultValues());

        companion.setCustomName(Component.literal("Bob"));
        companion.setHealth(5.0F);
        companion.setLeftHanded(true);
        companion.setAggressive(true);
        companion.setNoAi(true);
        Map<Integer, Object> after = values(companion.getEntityData().getNonDefaultValues());
        Set<Integer> changed = after.keySet().stream()
                .filter(id -> !Objects.equals(before.get(id), after.get(id)))
                .collect(Collectors.toSet());
        Set<Integer> mobIds = changed.stream().filter(id -> id >= Companion.SHARED_DATA_IDS).collect(Collectors.toSet());
        helper.assertValueEqual(mobIds, Set.of(Companion.SHARED_DATA_IDS), "ids of the changes past the boundary");

        tracked.sendChanges();
        helper.assertValueEqual(dirty.size(), 1, "data packets of the update");
        helper.assertValueEqual(
                ids(dirty.getFirst()),
                changed.stream().filter(id -> id < Companion.SHARED_DATA_IDS).collect(Collectors.toSet()),
                "ids of the update's data packet");

        List<ClientboundSetEntityDataPacket> pairing = new ArrayList<>();
        tracked.sendPairingData(null, packet -> {
            if (packet instanceof ClientboundSetEntityDataPacket data) {
                pairing.add(data);
            }
        });
        helper.assertValueEqual(pairing.size(), 1, "data packets when a client starts tracking it");
        helper.assertValueEqual(
                ids(pairing.getFirst()),
                after.keySet().stream().filter(id -> id < Companion.SHARED_DATA_IDS).collect(Collectors.toSet()),
                "ids of the pairing data packet");
        helper.succeed();
    }

    /**
     * A change to {@code Mob}'s data alone sends no data packet at all: without its entries,
     * nothing is left to send, and an empty packet would still go to every client that sees it.
     */
    @GameTest
    public void sendsNoDataPacketForAMobChangeAlone(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        List<ClientboundSetEntityDataPacket> dirty = new ArrayList<>();
        ServerEntity tracked = new ServerEntity(
                helper.getLevel(), companion, UpdateInterval.periodic(2), true, new CapturingSynchronizer(dirty));
        companion.getEntityData().packDirty();

        companion.setAggressive(true);
        helper.assertTrue(companion.getEntityData().isDirty(), "the change left nothing to send");
        tracked.sendChanges();

        helper.assertValueEqual(dirty.size(), 0, "data packets of the update");
        helper.assertTrue(!companion.getEntityData().isDirty(), "the change is still waiting to be sent");
        helper.succeed();
    }

    /**
     * A companion whose only data set apart from its defaults is {@code Mob}'s sends no data packet
     * when a client starts tracking it.
     */
    @GameTest
    public void sendsNoPairingDataPacketForMobDataAlone(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        // Its health is the only other value away from its default.
        companion.setHealth(1.0F);
        companion.setAggressive(true);
        Map<Integer, Object> set = values(companion.getEntityData().getNonDefaultValues());
        helper.assertValueEqual(set.keySet(), Set.of(Companion.SHARED_DATA_IDS), "ids set apart from their defaults");
        ServerEntity tracked = new ServerEntity(
                helper.getLevel(), companion, UpdateInterval.periodic(2), true, new CapturingSynchronizer(new ArrayList<>()));

        List<ClientboundSetEntityDataPacket> pairing = new ArrayList<>();
        tracked.sendPairingData(null, packet -> {
            if (packet instanceof ClientboundSetEntityDataPacket data) {
                pairing.add(data);
            }
        });
        helper.assertValueEqual(pairing.size(), 0, "data packets when a client starts tracking it");
        helper.succeed();
    }

    /**
     * Finalized, it is right-handed even when {@code Mob}'s roll makes it left-handed, as it is on
     * every client: the random here always rolls under the 5%.
     */
    @GameTest
    public void isNeverLeftHandedOnceFinalized(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        RandomSource leftHanded = new SingleThreadedRandomSource(0L) {
            @Override
            public float nextFloat() {
                return 0.0F;
            }
        };
        ServerLevelAccessor rolling = (ServerLevelAccessor) Proxy.newProxyInstance(
                ServerLevelAccessor.class.getClassLoader(),
                new Class<?>[] {ServerLevelAccessor.class},
                (proxy, method, args) -> method.getName().equals("getRandom") && method.getParameterCount() == 0
                        ? leftHanded
                        : method.invoke(level, args));

        companion.finalizeSpawn(
                rolling, level.getCurrentDifficultyAt(companion.blockPosition()), EntitySpawnReason.COMMAND, null);

        helper.assertTrue(!companion.isLeftHanded(), "a finalized companion is left-handed");
        helper.succeed();
    }

    /**
     * 150 blocks from the only player, beyond the 128 at which a mob despawns at once, the
     * companion stays where a zombie does not. Neither is marked persistent: the companion is by
     * its class. Its own batch, at normal difficulty: no other test's player comes near, and the
     * zombie does not leave for peacefulness.
     */
    @GameTest(environment = "am_i_alone_gametest:despawning", maxTicks = 60)
    public void doesNotDespawnFarFromPlayers(GameTestHelper helper) {
        Entity companion = helper.spawnEntity(Companions.TYPE, 1, 2, 1).requirePersistence(false).spawn();
        Zombie zombie = helper.spawnEntity(EntityTypes.ZOMBIE, 1, 2, 3).requirePersistence(false).spawn();
        ServerPlayer player = CompanionInventoryServerGameTest.connectPlayer(helper, "far_away");
        player.snapTo(helper.absoluteVec(new Vec3(151.5, 2.0, 2.0)));
        helper.runAfterDelay(20, () -> {
            boolean zombieGone = zombie.isRemoved();
            boolean companionGone = companion.isRemoved();
            helper.getLevel().getServer().getPlayerList().remove(player);
            helper.assertTrue(zombieGone, "the control zombie did not despawn: nothing checked despawning");
            helper.assertTrue(!companionGone, "the companion despawned 150 blocks from the player");
            helper.succeed();
        });
    }

    /**
     * Killed by a player, it drops every item of its inventory and equipment intact. {@code Mob}
     * would drop an equipment slot by its drop chance, damaged: certain, at a chance of 1.
     */
    @GameTest
    public void dropsEverythingIntactWhenKilledByAPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        Map<EquipmentSlot, ItemStack> equipment = Map.of(
                EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE),
                EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD),
                EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET),
                EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE),
                EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS),
                EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        equipment.forEach((slot, stack) -> {
            companion.setItemSlot(slot, stack.copy());
            companion.setDropChance(slot, 1.0F);
        });
        companion.inventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        companion.inventory().setItem(CompanionInventory.PRIMARY_WEAPON, new ItemStack(Items.IRON_SWORD));
        Player killer = helper.makeMockPlayer(GameType.SURVIVAL);

        companion.setLastHurtByPlayer(killer, 100);
        companion.kill(level);

        List<ItemStack> dropped = level.getEntitiesOfClass(ItemEntity.class, companion.getBoundingBox().inflate(4)).stream()
                .map(ItemEntity::getItem)
                .toList();
        List<ItemStack> expected = new ArrayList<>(equipment.values());
        expected.add(new ItemStack(Items.DIAMOND, 5));
        expected.add(new ItemStack(Items.IRON_SWORD));
        helper.assertValueEqual(dropped.size(), expected.size(), "stacks dropped: " + dropped);
        for (ItemStack stack : expected) {
            helper.assertTrue(
                    dropped.stream().anyMatch(drop -> ItemStack.matches(drop, stack)),
                    stack + " was not dropped intact: " + dropped.stream().map(drop -> drop + " damage " + drop.getDamageValue()).toList());
        }
        helper.succeed();
    }

    /** A save of the companion before it was a mob has none of {@code Mob}'s keys: it loads, with their defaults. */
    @GameTest
    public void loadsASaveWithoutMobKeys(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        companion.setLeftHanded(true);
        companion.setNoAi(true);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        companion.save(output);
        CompoundTag tag = output.buildResult();
        for (String key : List.of("CanPickUpLoot", "PersistenceRequired", "LeftHanded", "NoAI", "drop_chances",
                "leash", "home_pos", "home_radius", "DeathLootTable", "DeathLootTableSeed")) {
            tag.remove(key);
        }
        companion.discard();

        Entity loaded = EntityType.loadEntityRecursive(
                TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag),
                level,
                EntitySpawnReason.LOAD,
                entity -> entity);
        helper.assertTrue(loaded instanceof Companion, "the save did not load back as a companion: " + loaded);
        Companion back = (Companion) loaded;
        helper.assertTrue(!back.isLeftHanded() && !back.isNoAi(), "Mob's defaults were not applied");
        helper.assertTrue(!back.isPersistenceRequired() && back.requiresCustomPersistence(), "it is not persistent by its class");
        helper.assertValueEqual(back.identity(), companion.identity(), "identity");
        helper.succeed();
    }

    /** A sneaking player with a lead does not leash it, and keeps the lead. */
    @GameTest
    public void refusesALead(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        // Within a lead's reach.
        player.snapTo(helper.absoluteVec(new Vec3(1.5, 2.0, 2.5)));
        ItemStack lead = new ItemStack(Items.LEAD);
        player.setItemInHand(InteractionHand.MAIN_HAND, lead);
        player.setShiftKeyDown(true);

        player.interactOn(companion, InteractionHand.MAIN_HAND, companion.position());

        helper.assertTrue(!companion.isLeashed(), "a lead leashed the companion");
        helper.assertValueEqual(lead.getCount(), 1, "leads left");
        helper.succeed();
    }

    /** A dispenser equips it with armor, as it did before it was a mob, which takes none unless it picks up loot. */
    @GameTest
    public void takesArmorFromADispenser(GameTestHelper helper) {
        Companion companion = (Companion) helper.spawn(Companions.TYPE, 1, 2, 1);
        helper.assertTrue(
                companion.canEquipWithDispenser(new ItemStack(Items.IRON_HELMET)),
                "a dispenser cannot equip the companion with a helmet");
        helper.succeed();
    }

    private static Map<Integer, Object> values(List<SynchedEntityData.DataValue<?>> values) {
        Map<Integer, Object> byId = new HashMap<>();
        if (values != null) {
            values.forEach(value -> byId.put(value.id(), value.value()));
        }
        return byId;
    }

    private static Set<Integer> ids(ClientboundSetEntityDataPacket packet) {
        return packet.packedItems().stream().map(SynchedEntityData.DataValue::id).collect(Collectors.toSet());
    }

    /** Keeps the data packets a tracked entity sends to the players that see it. */
    private record CapturingSynchronizer(List<ClientboundSetEntityDataPacket> sent) implements ServerEntity.Synchronizer {
        @Override
        public void sendToTrackingPlayers(Packet<? super ClientGamePacketListener> packet) {
            keep(packet);
        }

        @Override
        public void sendToTrackingPlayersAndSelf(Packet<? super ClientGamePacketListener> packet) {
            keep(packet);
        }

        @Override
        public void sendToTrackingPlayersFiltered(
                Packet<? super ClientGamePacketListener> packet, Predicate<ServerPlayer> predicate) {
            keep(packet);
        }

        private void keep(Packet<?> packet) {
            if (packet instanceof ClientboundSetEntityDataPacket data) {
                sent.add(data);
            }
        }
    }
}
