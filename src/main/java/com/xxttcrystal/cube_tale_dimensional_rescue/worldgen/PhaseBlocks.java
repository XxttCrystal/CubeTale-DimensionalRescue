package com.xxttcrystal.cube_tale_dimensional_rescue.worldgen;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PhaseBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(DimensionalRescue.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DimensionalRescue.MOD_ID);
    public static final PhaseBlocks ICE = new PhaseBlocks("ice", false);
    public static final PhaseBlocks FIRE = new PhaseBlocks("fire", true);

    public final DeferredBlock<Block> sand, sandstone, cut, dirt, turf, grass, stone, cobble, bricks, log, leaves, planks, sapling;
    public final DeferredBlock<Block> stairs, slab, wall;
    final ResourceKey<ConfiguredFeature<?,?>> pine;
    private final String prefix;
    private final boolean hot;

    private PhaseBlocks(String name, boolean hot) {
        prefix = name + "_";
        this.hot = hot;
        pine = ResourceKey.create(Registries.CONFIGURED_FEATURE,DimensionalRescue.id(prefix+"pine"));
        var grower = new TreeGrower(pine.location().toString(),Optional.empty(),Optional.of(pine),Optional.empty());
        sand = add("sand",Blocks.SAND,p -> new ColoredFallingBlock(new ColorRGBA(hot ? 0xe65827 : 0x93d9fc),p));
        sandstone = add("sandstone",Blocks.SANDSTONE,Block::new);
        cut = add("cut_sandstone",Blocks.CUT_SANDSTONE,Block::new);
        stairs = add("sandstone_stairs",Blocks.SANDSTONE_STAIRS,p -> new StairBlock(sandstone.get().defaultBlockState(),p));
        slab = add("sandstone_slab",Blocks.SANDSTONE_SLAB,SlabBlock::new);
        wall = add("sandstone_wall",Blocks.SANDSTONE_WALL,WallBlock::new);
        dirt = add("dirt",Blocks.DIRT,Block::new);
        turf = add("grass_block",Blocks.DIRT, p -> new Block(p.sound(SoundType.GRASS)));
        grass = add("grass",Blocks.SHORT_GRASS,TallGrassBlock::new);
        stone = add("stone",Blocks.STONE,Block::new);
        cobble = add("cobblestone",Blocks.COBBLESTONE,Block::new);
        bricks = add("stone_bricks",Blocks.STONE_BRICKS,Block::new);
        log = add("pine_log",Blocks.SPRUCE_LOG,RotatedPillarBlock::new);
        leaves = add("pine_leaves",Blocks.SPRUCE_LEAVES,LeavesBlock::new);
        planks = add("pine_planks",Blocks.SPRUCE_PLANKS,Block::new);
        sapling = add("pine_sapling",Blocks.SPRUCE_SAPLING,p -> new SaplingBlock(grower,p));
    }

    private DeferredBlock<Block> add(String name, Block like, Function<Properties,Block> factory) {
        var block = BLOCKS.register(prefix+name, () -> factory.apply(Properties.ofFullCopy(like)
                .mapColor(hot ? MapColor.COLOR_RED : MapColor.ICE)));
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(PhaseBlocks::tab);
    }

    private static void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey()==CreativeModeTabs.NATURAL_BLOCKS)
            ITEMS.getEntries().forEach(item -> event.accept(item.get()));
    }

    // Only called while decorating the custom overworld. Preserve log axes and leaf distance.
    public BlockState decorate(BlockState s) {
        if (s.is(Blocks.WATER) || s.is(Blocks.BUBBLE_COLUMN)) return (hot ? Blocks.LAVA : Blocks.ICE).defaultBlockState();
        if (s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED))
            s = s.setValue(BlockStateProperties.WATERLOGGED,false);
        if (s.is(Blocks.GRASS_BLOCK)) return turf.get().defaultBlockState();
        if (s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.PODZOL) || s.is(Blocks.ROOTED_DIRT))
            return dirt.get().defaultBlockState();
        if (s.is(Blocks.SHORT_GRASS) || s.is(Blocks.FERN)) return grass.get().defaultBlockState();
        if (s.is(Blocks.SAND) || s.is(Blocks.RED_SAND)) return sand.get().defaultBlockState();
        if (s.is(Blocks.SANDSTONE_STAIRS) || s.is(Blocks.SMOOTH_SANDSTONE_STAIRS) || s.is(Blocks.RED_SANDSTONE_STAIRS)
                || s.is(Blocks.SMOOTH_RED_SANDSTONE_STAIRS)) return stairs.get().withPropertiesOf(s);
        if (s.is(Blocks.SANDSTONE_SLAB) || s.is(Blocks.SMOOTH_SANDSTONE_SLAB) || s.is(Blocks.CUT_SANDSTONE_SLAB)
                || s.is(Blocks.RED_SANDSTONE_SLAB) || s.is(Blocks.SMOOTH_RED_SANDSTONE_SLAB)
                || s.is(Blocks.CUT_RED_SANDSTONE_SLAB)) return slab.get().withPropertiesOf(s);
        if (s.is(Blocks.SANDSTONE_WALL) || s.is(Blocks.RED_SANDSTONE_WALL)) return wall.get().withPropertiesOf(s);
        if (s.is(Blocks.CHISELED_SANDSTONE) || s.is(Blocks.CHISELED_RED_SANDSTONE)) return cut.get().defaultBlockState();
        if (s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)) return sandstone.get().defaultBlockState();
        if (s.is(Blocks.CUT_SANDSTONE) || s.is(Blocks.CUT_RED_SANDSTONE)
                || s.is(Blocks.SMOOTH_SANDSTONE) || s.is(Blocks.SMOOTH_RED_SANDSTONE)) return cut.get().defaultBlockState();
        if (s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE))
            return (hot ? Blocks.MAGMA_BLOCK : cobble.get()).defaultBlockState();
        if (s.is(Blocks.STONE)) return stone.get().defaultBlockState();
        if (s.is(Blocks.STONE_BRICKS) || s.is(Blocks.MOSSY_STONE_BRICKS)) return bricks.get().defaultBlockState();
        if (s.is(BlockTags.LOGS_THAT_BURN) && s.getBlock() instanceof RotatedPillarBlock) return log.get().withPropertiesOf(s);
        if (s.is(BlockTags.LEAVES) && s.getBlock() instanceof LeavesBlock) return leaves.get().withPropertiesOf(s);
        if (s.is(BlockTags.PLANKS)) return planks.get().defaultBlockState();
        return s;
    }
}
