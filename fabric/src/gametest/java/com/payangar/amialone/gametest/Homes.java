package com.payangar.amialone.gametest;

import com.payangar.amialone.companion.Companion;
import com.payangar.amialone.companion.Companions;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * What the gametests of a companion's home share: a plot of land, beds, and what a bed's point of
 * interest and an entity's {@code HOME} say.
 *
 * <p>A companion claims a free bed within 48 blocks, and gametests run side by side a few blocks
 * apart: each test of a home runs in the middle of its own {@link #PLOT}, 112 blocks across, so no
 * companion of another test reaches its beds and none of its companions reaches another's.
 *
 * <p>A gametest stands on barriers, where vanilla's random walks find no spot to go to: each test
 * first lays a floor of stone over them ({@link #layFloor}).
 */
final class Homes {
    /** A plot of land 112 blocks across, empty: the middle is more than 48 blocks from any other test. */
    static final String PLOT = "am_i_alone_gametest:village_plot";
    /** The clock time at 1000, morning: companions are idle. */
    static final String DAY = "am_i_alone_gametest:day";
    /** The clock time at 13000, night: companions rest. */
    static final String NIGHT = "am_i_alone_gametest:night";
    /**
     * The same night, in a batch of its own: a test that moves the clock to the morning would wake
     * the companions of the other tests of its batch.
     */
    static final String NIGHT_TO_MORNING = "am_i_alone_gametest:night_to_morning";
    /**
     * The same night again, in a batch of its own: a test that moves the clock to the morning and on
     * to the next night, after more than a minute of this one.
     */
    static final String LONG_NIGHT = "am_i_alone_gametest:long_night";
    /**
     * The morning, in a batch of its own: a test that moves the clock on to the night would put the
     * companions of the other tests of its batch to bed.
     */
    static final String DAY_TO_NIGHT = "am_i_alone_gametest:day_to_night";

    private static final int MIDDLE = 56;
    /** How far from the middle the floor reaches: as far as a bed is claimed from. */
    private static final int FLOOR_RADIUS = 48;

    private Homes() {}

    /** The ground in the middle of the plot, {@code dx} and {@code dz} from it: where an entity stands, absolute. */
    static BlockPos ground(GameTestHelper helper, int dx, int dz) {
        BlockPos column = helper.absolutePos(new BlockPos(MIDDLE + dx, 0, MIDDLE + dz));
        int y = helper.getLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
        return new BlockPos(column.getX(), y, column.getZ());
    }

    /** Lays a floor of stone around the middle of the plot, over the barriers a gametest stands on. */
    static void layFloor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos middle = ground(helper, 0, 0).below();
        for (int dx = -FLOOR_RADIUS; dx <= FLOOR_RADIUS; dx++) {
            for (int dz = -FLOOR_RADIUS; dz <= FLOOR_RADIUS; dz++) {
                level.setBlock(middle.offset(dx, 0, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** A companion standing at {@code pos}, absolute. */
    static Companion companionAt(GameTestHelper helper, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        Companion companion = (Companion) Companions.TYPE.create(level, EntitySpawnReason.COMMAND);
        companion.snapTo(Vec3.atBottomCenterOf(pos), 0.0F, 0.0F);
        level.addFreshEntity(companion);
        return companion;
    }

    /** An adult villager standing at {@code pos}, absolute. */
    static Villager villagerAt(GameTestHelper helper, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
        villager.snapTo(Vec3.atBottomCenterOf(pos), 0.0F, 0.0F);
        level.addFreshEntity(villager);
        return villager;
    }

    /** A red bed whose foot is at {@code foot}, absolute, and whose head is towards {@code facing}: its head. */
    static BlockPos placeBed(GameTestHelper helper, BlockPos foot, Direction facing) {
        ServerLevel level = helper.getLevel();
        BlockState bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, facing);
        BlockPos head = foot.relative(facing);
        level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        level.setBlockAndUpdate(head, bed.setValue(BedBlock.PART, BedPart.HEAD));
        return head;
    }

    /** Breaks the bed whose head is {@code head}, both halves. */
    static void breakBed(GameTestHelper helper, BlockPos head) {
        ServerLevel level = helper.getLevel();
        BlockState state = level.getBlockState(head);
        BlockPos foot = head.relative(state.getValue(BedBlock.FACING).getOpposite());
        level.removeBlock(head, false);
        level.removeBlock(foot, false);
    }

    /** The bed {@code entity} has as its home, absolute, if any; none for a Brain without a home. */
    static Optional<BlockPos> home(LivingEntity entity) {
        Optional<GlobalPos> home = entity.getBrain().getMemoryInternal(MemoryModuleType.HOME);
        return home == null ? Optional.empty() : home.map(GlobalPos::pos);
    }

    /** Makes {@code entity}'s home the bed of {@code head}, taking its ticket, as claiming it does. */
    static void giveHome(GameTestHelper helper, LivingEntity entity, BlockPos head) {
        take(helper, head);
        entity.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(helper.getLevel().dimension(), head));
    }

    /** Takes the ticket of the bed of {@code head}, as a claimant does. */
    static void take(GameTestHelper helper, BlockPos head) {
        helper.getLevel().getPoiManager().take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(head), head, 1);
    }

    /** Whether the bed of {@code head} has its ticket taken: nobody else can claim it. */
    static boolean taken(GameTestHelper helper, BlockPos head) {
        return helper.getLevel().getPoiManager()
                        .getCountInRange(type -> type.is(PoiTypes.HOME), head, 0, PoiManager.Occupancy.HAS_SPACE)
                == 0;
    }

    /** Sets the overworld's clock, which the villager schedule follows, to {@code ticks}. */
    static void setClock(GameTestHelper helper, long ticks) {
        ServerLevel level = helper.getLevel();
        level.getServer().clockManager().setTotalTicks(
                level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD), ticks);
    }

    /** The overworld's clock. */
    static long clock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return level.getServer().clockManager().getInstance(
                        level.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD))
                .totalTicks();
    }
}
