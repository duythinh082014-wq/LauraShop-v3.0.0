package com.laurashop.shop;

import com.laurashop.item.ModItems;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.village.VillagerProfession;

public class ShopBuilder {

    public static int countObstacles(ServerWorld world, BlockPos origin) {
        int obstacles = 0;
        for (int x = -7; x <= 7; x++) {
            for (int z = -8; z <= 9; z++) {
                for (int y = 0; y <= 6; y++) {
                    BlockState st = world.getBlockState(origin.add(x, y, z));
                    if (!st.isAir() && !st.isOf(Blocks.GRASS) && !st.isOf(Blocks.TALL_GRASS)) {
                        obstacles++;
                    }
                }
            }
        }
        return obstacles;
    }

    public static void buildShop(ServerWorld world, BlockPos origin, ShopStyle style, int level, int branchId) {
        BlockState floor = switch (style) {
            case MODERN -> Blocks.QUARTZ_BLOCK.getDefaultState();
            case BAMBOO -> Blocks.BAMBOO_PLANKS.getDefaultState();
            default -> Blocks.OAK_PLANKS.getDefaultState();
        };
        BlockState wall = switch (style) {
            case MODERN -> Blocks.WHITE_CONCRETE.getDefaultState();
            case BAMBOO -> Blocks.STRIPPED_BAMBOO_BLOCK.getDefaultState();
            default -> Blocks.STRIPPED_OAK_LOG.getDefaultState();
        };
        BlockState pillar = switch (style) {
            case MODERN -> Blocks.BLACK_CONCRETE.getDefaultState();
            case BAMBOO -> Blocks.OAK_LOG.getDefaultState();
            default -> Blocks.DARK_OAK_LOG.getDefaultState();
        };
        BlockState roof = switch (style) {
            case MODERN -> Blocks.BLACK_CONCRETE.getDefaultState();
            case BAMBOO -> Blocks.BAMBOO_MOSAIC_SLAB.getDefaultState();
            default -> Blocks.SPRUCE_PLANKS.getDefaultState();
        };
        BlockState awningA = switch (style) {
            case MODERN -> Blocks.CYAN_WOOL.getDefaultState();
            case BAMBOO -> Blocks.YELLOW_WOOL.getDefaultState();
            default -> Blocks.RED_WOOL.getDefaultState();
        };
        BlockState awningB = Blocks.WHITE_WOOL.getDefaultState();

        // Cấp 1: 9x9 | Cấp 2: 13x11 (rộng rãi + bàn VIP trong nhà + thảm) | Cấp 3: 15x13 + TẦNG 2 CÓ CẦU THANG & BAN CÔNG!
        int halfW = level == 1 ? 4 : (level == 2 ? 6 : 7);
        int backZ = level == 1 ? 4 : (level == 2 ? 5 : 6);
        int floorH = 4;

        // 1. Sân trước hiên quán (z = -8..-5)
        for (int x = -halfW; x <= halfW; x++) {
            for (int z = -8; z <= -5; z++) {
                world.setBlockState(origin.add(x, -1, z), Blocks.STONE_BRICKS.getDefaultState(), 2);
                for (int y = 0; y <= 10; y++) {
                    world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
            }
            world.setBlockState(origin.add(x, 3, -5), (Math.abs(x) % 2 == 0) ? awningA : awningB, 2);
        }
        placeCafeTable(world, origin.add(-3, 0, -6));
        placeCafeTable(world, origin.add(3, 0, -6));
        world.setBlockState(origin.add(-2, 0, -5), Blocks.POTTED_OXEYE_DAISY.getDefaultState(), 2);
        world.setBlockState(origin.add(2, 0, -5), Blocks.POTTED_POPPY.getDefaultState(), 2);

        // 2. Tầng 1 (z = -4..backZ)
        for (int x = -halfW; x <= halfW; x++) {
            for (int z = -4; z <= backZ; z++) {
                BlockState f = (level >= 2 && Math.abs(x) <= 1 && z < 0) ? Blocks.RED_CARPET.getDefaultState() : floor;
                world.setBlockState(origin.add(x, -1, z), floor, 2);
                for (int y = 0; y <= 11; y++) {
                    world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
                if (level >= 2 && Math.abs(x) <= 1 && z >= -4 && z <= -1) {
                    world.setBlockState(origin.add(x, 0, z), Blocks.ORANGE_CARPET.getDefaultState(), 2);
                }

                boolean isCorner = Math.abs(x) == halfW && (z == -4 || z == backZ);
                boolean isEdge = Math.abs(x) == halfW || z == -4 || z == backZ;
                for (int y = 0; y < floorH; y++) {
                    if (isCorner) {
                        world.setBlockState(origin.add(x, y, z), pillar, 2);
                    } else if (isEdge) {
                        boolean isDoorFront = (z == -4 && Math.abs(x) <= 1 && y <= 2);
                        boolean isDoorBack = (z == backZ && x == 0 && y <= 1);
                        boolean isWindow = (y == 1 || y == 2) && (Math.abs(x) == halfW && z > -4 && z < backZ || z == -4 && Math.abs(x) >= 2 && Math.abs(x) < halfW);
                        if (isDoorFront || isDoorBack) {
                            world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                        } else if (isWindow) {
                            world.setBlockState(origin.add(x, y, z), Blocks.GLASS_PANE.getDefaultState(), 2);
                        } else {
                            world.setBlockState(origin.add(x, y, z), wall, 2);
                        }
                    }
                }
                world.setBlockState(origin.add(x, floorH, z), roof, 2);
            }
        }

        // Quầy bar + Kệ trưng bày sau quầy ở Cấp 2+
        for (int x = -2; x <= 2; x++) {
            world.setBlockState(origin.add(x, 0, 0), Blocks.DARK_OAK_PLANKS.getDefaultState(), 2);
            world.setBlockState(origin.add(x, 0, 1), Blocks.SMOOTH_QUARTZ_SLAB.getDefaultState(), 2);
        }
        if (level >= 2) {
            world.setBlockState(origin.add(-4, 0, -2), Blocks.OAK_FENCE.getDefaultState(), 2);
            world.setBlockState(origin.add(-4, 1, -2), Blocks.OAK_PRESSURE_PLATE.getDefaultState(), 2);
            world.setBlockState(origin.add(4, 0, -2), Blocks.OAK_FENCE.getDefaultState(), 2);
            world.setBlockState(origin.add(4, 1, -2), Blocks.OAK_PRESSURE_PLATE.getDefaultState(), 2);
            world.setBlockState(origin.add(-3, 0, backZ - 1), Blocks.BOOKSHELF.getDefaultState(), 2);
            world.setBlockState(origin.add(3, 0, backZ - 1), Blocks.BARREL.getDefaultState(), 2);
        }
        world.setBlockState(origin.add(0, floorH - 1, 0), Blocks.CHAIN.getDefaultState(), 2);
        world.setBlockState(origin.add(0, floorH - 2, 0), Blocks.LANTERN.getDefaultState(), 2);

        // Giường ngủ
        BlockPos bedPos = origin.add(-halfW + 1, 0, backZ - 1);
        world.setBlockState(bedPos, Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.FOOT), 2);
        world.setBlockState(bedPos.north(), Blocks.RED_BED.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.HEAD), 2);

        // 3. CẤP 3: XÂY HẲN TẦNG 2 SANG TRỌNG + CẦU THANG + BAN CÔNG + ĐÀI PHUN NƯỚC!
        if (level >= 3) {
            int y2 = floorH + 1; // Cao độ sàn tầng 2 = 5
            // Đục lỗ cầu thang bên phải trong quán (x = 5, z = 1..4)
            for (int step = 0; step < 5; step++) {
                world.setBlockState(origin.add(5, floorH, 1 + step), Blocks.AIR.getDefaultState(), 2);
                world.setBlockState(origin.add(5, step, 1 + step), Blocks.OAK_STAIRS.getDefaultState(), 2);
            }
            // Tường & Lan can Tầng 2
            for (int x = -halfW; x <= halfW; x++) {
                for (int z = -4; z <= backZ; z++) {
                    boolean isEdge2 = Math.abs(x) == halfW || z == -4 || z == backZ;
                    if (isEdge2) {
                        world.setBlockState(origin.add(x, y2, z), Blocks.OAK_FENCE.getDefaultState(), 2);
                    }
                    if (Math.abs(x) == halfW && (z == -4 || z == backZ)) {
                        for (int h = 0; h < 4; h++) {
                            world.setBlockState(origin.add(x, y2 + h, z), pillar, 2);
                        }
                    }
                    // Mái chóp tầng 2 + đèn chùm SEA_LANTERN
                    world.setBlockState(origin.add(x, y2 + 4, z), roof, 2);
                }
            }
            world.setBlockState(origin.add(0, y2 + 3, 0), Blocks.SEA_LANTERN.getDefaultState(), 2);
            placeCafeTable(world, origin.add(-3, y2, -1));
            placeCafeTable(world, origin.add(2, y2, -1));
            // Bồn hoa trước sân
            world.setBlockState(origin.add(-6, 0, -7), Blocks.WATER.getDefaultState(), 2);
            world.setBlockState(origin.add(6, 0, -7), Blocks.WATER.getDefaultState(), 2);
        }

        // Rương công thức & nguyên liệu đầu (chỉ đặt ở cấp 1)
        if (level == 1) {
            BlockPos chestPos = origin.add(halfW - 1, 0, 2);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.WEST), 2);
            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setStack(0, createRecipeBook());
                chest.setStack(1, new ItemStack(ModItems.LAURA_COFFEE_BOX, 1));
                chest.setStack(2, new ItemStack(Items.GLASS, 14));
                chest.setStack(3, new ItemStack(Items.STICK, 16));
                chest.setStack(4, new ItemStack(Items.WATER_BUCKET, 1));
                chest.setStack(5, new ItemStack(Items.COCOA_BEANS, 16));
            }
        }

        // 4. Sân Sau Quán (z = backZ+1 .. backZ+4)
        for (int x = -4; x <= 4; x++) {
            for (int z = backZ + 1; z <= backZ + 4; z++) {
                world.setBlockState(origin.add(x, -1, z), Blocks.COBBLESTONE.getDefaultState(), 2);
                for (int y = 0; y <= 3; y++) {
                    world.setBlockState(origin.add(x, y, z), Blocks.AIR.getDefaultState(), 2);
                }
                if (Math.abs(x) == 4 || z == backZ + 4) {
                    world.setBlockState(origin.add(x, 0, z), Blocks.OAK_FENCE.getDefaultState(), 2);
                }
            }
        }

        // Đặt Bảng 3D MỞ/ĐÓNG treo trước cổng quán (chỉ spawn ở cấp 1 để không trùng)
        if (level == 1) {
            ArmorStandEntity signStand = new ArmorStandEntity(world, origin.getX() + 0.5, origin.getY() + 1.8, origin.getZ() - 5.2);
            signStand.setInvisible(true);
            signStand.setNoGravity(true);
            signStand.setInvulnerable(true);
            signStand.setSilent(true);
            signStand.equipStack(EquipmentSlot.HEAD, new ItemStack(ModItems.SIGN_OPEN));
            signStand.setCustomName(Text.literal("🪧 Bảng MỞ / ĐÓNG CN #" + branchId + " (Chuột Phải)").formatted(Formatting.GREEN, Formatting.BOLD));
            signStand.setCustomNameVisible(true);
            world.spawnEntity(signStand);

            VillagerEntity manager = EntityType.VILLAGER.create(world);
            if (manager != null) {
                manager.refreshPositionAndAngles(origin.getX() + 0.5, origin.getY(), origin.getZ() + backZ + 2.5, 180, 0);
                manager.setAiDisabled(true);
                manager.setInvulnerable(true);
                manager.setVillagerData(manager.getVillagerData().withProfession(VillagerProfession.CARTOGRAPHER));
                manager.setCustomName(Text.literal("⚙ Ông Bảy - Quản Lý CN #" + branchId + " (Chuột Phải)").formatted(Formatting.GOLD, Formatting.BOLD));
                manager.setCustomNameVisible(true);
                world.spawnEntity(manager);
            }
        }
    }

    private static void placeCafeTable(ServerWorld world, BlockPos pos) {
        world.setBlockState(pos, Blocks.OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(pos.up(), Blocks.OAK_PRESSURE_PLATE.getDefaultState(), 2);
        world.setBlockState(pos.east(), Blocks.OAK_STAIRS.getDefaultState(), 2);
    }

    private static ItemStack createRecipeBook() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        NbtCompound nbt = new NbtCompound();
        nbt.putString("title", "Sổ Tay Pha Chế Laura Coffee");
        nbt.putString("author", "Laura Sunshine");
        NbtList pages = new NbtList();
        pages.add(NbtString.of(Text.Serializer.toJson(Text.literal(
                "§6§lCHUỖI QUÁN LAURA COFFEE§r\n\n" +
                "1. §lHộp Laura Coffee§r:\n8 Hạt Ca Cao + 1 Thỏi Vàng.\nĐè chuột phải 1s ra 10 gói!\n\n" +
                "2. §lCốc Thủy Tinh§r:\n7 Kính xếp chữ U."
        ))));
        pages.add(NbtString.of(Text.Serializer.toJson(Text.literal(
                "3. §lPha Tay§r:\nCốc + Que Gỗ + Xô Nước + Gói.\n\n" +
                "4. §lBảng MỞ/ĐÓNG§r:\nBấm chuột phải vào bảng treo trước cửa để lật Mở/Đóng quán bất cứ lúc nào!"
        ))));
        nbt.put("pages", pages);
        book.setNbt(nbt);
        return book;
    }
}
