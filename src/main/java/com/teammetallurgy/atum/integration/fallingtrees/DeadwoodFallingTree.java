package com.teammetallurgy.atum.integration.fallingtrees;

import com.teammetallurgy.atum.Atum;
import com.teammetallurgy.atum.blocks.wood.DeadwoodBranchBlock;
import com.teammetallurgy.atum.blocks.wood.DeadwoodLogBlock;
import com.teammetallurgy.atum.init.AtumBlocks;
import me.adda.enhanced_falling_trees.api.TreeRegistry;
import me.adda.enhanced_falling_trees.config.FallingTreesConfig;
import me.adda.enhanced_falling_trees.entity.TreeEntity;
import me.adda.enhanced_falling_trees.event.EventHandler;
import me.adda.enhanced_falling_trees.trees.DefaultTree;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;

public final class DeadwoodFallingTree extends DefaultTree {
    private static final int MAX_TRUNK_HEIGHT = 32;

    public static void register() {
        var tree = new DeadwoodFallingTree();
        TreeRegistry.register(new ResourceLocation(Atum.MOD_ID, "deadwood"), () -> tree);
        // The generic tree also recognizes Deadwood logs and requires leaves. Dispatch our leafless tree explicitly.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, tree::onBreak);
    }

    private void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isNaturalTrunk(event.getState())) {
            return;
        }
        var requirements = FallingTreesConfig.getCommonConfig().limitations.treeFallRequirements;
        if (this.allowedToFall(event.getPlayer(), level, event.getPos(), requirements)
                && EventHandler.makeTreeFall(this, event.getPos(), level, event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @Override
    public boolean mineableBlock(BlockState state) {
        return false;
    }

    @Override
    public boolean baseBlockCheck(BlockState state) {
        return state.is(AtumBlocks.DEADWOOD_LOG.get()) && super.baseBlockCheck(state);
    }

    @Override
    public boolean extraRequiredBlockCheck(BlockState state) {
        return isNaturalTrunk(state);
    }

    @Override
    public boolean supportsParticles() {
        return false;
    }

    @Override
    public BlockState getParticleBlockState(TreeEntity entity) {
        return null;
    }

    @Override
    public Set<BlockPos> blockGatheringAlgorithm(BlockPos origin, LevelAccessor level) {
        Set<BlockPos> blocks = new LinkedHashSet<>();
        for (int height = 0; height < MAX_TRUNK_HEIGHT; height++) {
            BlockPos pos = origin.above(height);
            if (!isNaturalTrunk(level.getBlockState(pos))) {
                break;
            }
            blocks.add(pos);
        }

        // Follow only branches whose support points back to this tree.
        var pending = new ArrayDeque<>(blocks);
        int maxDistance = FallingTreesConfig.getCommonConfig().limitations.maxTreeDistance;
        while (!pending.isEmpty()) {
            BlockPos pos = pending.removeFirst();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (next.getY() < origin.getY() || !level.hasChunkAt(next) || blocks.contains(next)) {
                    continue;
                }
                BlockState branch = level.getBlockState(next);
                if (!branch.is(AtumBlocks.DEADWOOD_BRANCH.get())
                        || branch.getValue(DeadwoodBranchBlock.FACING) != direction.getOpposite()) {
                    continue;
                }
                if (Math.abs(next.getX() - origin.getX()) > maxDistance
                        || Math.abs(next.getZ() - origin.getZ()) > maxDistance
                        || next.getY() - origin.getY() >= MAX_TRUNK_HEIGHT) {
                    return Set.of();
                }
                blocks.add(next);
                pending.addLast(next);
            }
        }
        return blocks;
    }

    private boolean isNaturalTrunk(BlockState state) {
        return this.baseBlockCheck(state) && state.getValue(DeadwoodLogBlock.HAS_SCARAB);
    }
}
