package com.laurashop.shop;

import com.laurashop.item.ModItems;
import com.laurashop.item.ShopEggItem;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.structure.StructureKeys;
import org.joml.Vector3f;

import java.util.*;

public class ShopManager {
    private static final ServerBossBar MONEY_BAR = new ServerBossBar(
            Text.literal("💰 Quỹ Chuỗi Quán: 0 Xu").formatted(Formatting.GOLD, Formatting.BOLD),
            BossBar.Color.YELLOW,
            BossBar.Style.PROGRESS
    );

    private static final String[] VILLAGER_NAMES = {
            "Anh Tuấn", "Chị Lan", "Bác Ba", "Cô Tư", "Anh Minh", "Chú Hùng",
            "Bé Na", "Anh Khoa", "Chị Ngọc", "Bác Năm", "Chú Tám", "Cô Hương"
    };
    private static final String[] STAFF_NAMES = {"Bé Vy", "Anh Huy", "Chị Linh", "Bạn Nam"};
    private static final String[] GUARD_NAMES = {"Chú Sáu", "Anh Long", "Bác Bảo", "Anh Dũng"};

    private static final DustParticleEffect PREVIEW_PARTICLE = new DustParticleEffect(new Vector3f(0.1f, 0.95f, 0.3f), 1.4f);
    private static final Map<UUID, PendingPreview> PREVIEWS = new HashMap<>();
    private static final Map<UUID, CustomerOrder> CUSTOMERS = new HashMap<>();
    private static final Map<UUID, SignFlipAnim> SIGN_FLIPS = new HashMap<>();
    private static final Random RANDOM = new Random();
    private static int tickCounter = 0;

    public static void onPlayerJoin(ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        ShopState state = ShopState.get(server);
        updateHud(state);
        MONEY_BAR.addPlayer(player);

        if (!state.starterGiven) {
            state.starterGiven = true;
            state.markDirty();
            ServerWorld world = player.getServerWorld();
            Vec3d look = player.getRotationVector();
            BlockPos chestPos = BlockPos.ofFloored(player.getX() + look.x * 2.0, player.getY(), player.getZ() + look.z * 2.0);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, player.getHorizontalFacing().getOpposite()), 2);

            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                chest.setStack(11, new ItemStack(ModItems.SHOP_OAK_EGG));
                chest.setStack(13, new ItemStack(ModItems.SHOP_MODERN_EGG));
                chest.setStack(15, new ItemStack(ModItems.SHOP_BAMBOO_EGG));
            }
            player.sendMessage(Text.literal("🎁 Có 1 chiếc Rương trước mặt! Chọn DUY NHẤT 1 trong 3 kiểu quán rồi gõ 'da san sang' lên chat!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        }
    }

    public static void onChatMessage(ServerPlayerEntity player, String rawMsg) {
        String normalized = rawMsg.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("da san sang") || normalized.equals("đã sẵn sàng")) {
            MinecraftServer server = player.getServer();
            if (server != null) server.execute(() -> teleportToPlainsVillage(player));
        }
    }

    private static void teleportToPlainsVillage(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        BlockPos villagePos = null;
        var reg = world.getRegistryManager().get(RegistryKeys.STRUCTURE);
        var plainsOpt = reg.getEntry(StructureKeys.VILLAGE_PLAINS);
        if (plainsOpt.isPresent()) {
            var pair = world.getChunkManager().getChunkGenerator().locateStructure(
                    world, RegistryEntryList.of(plainsOpt.get()), player.getBlockPos(), 100, false);
            if (pair != null) villagePos = pair.getFirst();
        }
        if (villagePos == null) {
            villagePos = world.locateStructure(StructureTags.VILLAGE, player.getBlockPos(), 100, false);
        }
        if (villagePos == null) {
            player.sendMessage(Text.literal("✖ Không tìm thấy làng ở gần!").formatted(Formatting.RED), false);
            return;
        }

        // Ép nạp Chunk hoàn toàn và tìm đúng mặt đất ngoài trời để KHÔNG BAO GIỜ kẹt trong đá!
        int vx = villagePos.getX();
        int vz = villagePos.getZ();
        world.getChunk(vx >> 4, vz >> 4, ChunkStatus.FULL, true);

        int safeY = 100;
        for (int y = 200; y >= 50; y--) {
            BlockPos check = new BlockPos(vx, y, vz);
            if (!world.getBlockState(check).isAir() && world.isAir(check.up()) && world.isAir(check.up(2))) {
                safeY = y + 1;
                break;
            }
        }

        player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 120, 4, false, false));
        player.teleport(world, vx + 0.5, safeY + 0.2, vz + 0.5, player.getYaw(), player.getPitch());
        player.sendMessage(Text.literal("🏘 Đã tới làng đồng bằng an toàn! Tìm chỗ trống đẹp rồi bấm chuột phải Trứng Quán để căn vị trí!").formatted(Formatting.GREEN, Formatting.BOLD), false);
    }

    public static void requestPreview(ServerPlayerEntity player, BlockPos pos, ShopStyle style, boolean isBranchEgg) {
        PREVIEWS.put(player.getUuid(), new PendingPreview(player.getServerWorld(), pos, style, isBranchEgg, 300));
        int obstacles = ShopBuilder.countObstacles(player.getServerWorld(), pos);
        String status = obstacles <= 15 ? "§aThoáng đẹp, rất hợp để xây!" : "§eCó " + obstacles + " block vướng địa hình (sẽ tự dọn nếu Đồng ý)";

        player.sendMessage(Text.literal("📍 Đã căn vị trí " + style.getDisplayName() + " — " + status), false);
        MutableText buttons = Text.literal("👉 Chọn: ")
                .append(Text.literal("[ ✔ ĐỒNG Ý XÂY ]").formatted(Formatting.GREEN, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laurashop confirm"))))
                .append(Text.literal("   "))
                .append(Text.literal("[ ✖ HỦY BỎ ]").formatted(Formatting.RED, Formatting.BOLD)
                        .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/laurashop cancel"))));
        player.sendMessage(buttons, false);
    }

    public static void confirmBuild(ServerPlayerEntity player) {
        PendingPreview p = PREVIEWS.remove(player.getUuid());
        if (p == null) {
            player.sendMessage(Text.literal("✖ Bạn chưa căn vị trí nào!").formatted(Formatting.RED), false);
            return;
        }
        ShopState state = ShopState.get(player.getServer());
        BranchData branch = new BranchData();
        branch.id = state.branches.size() + 1;
        branch.origin = p.origin;
        branch.style = p.style.name();
        branch.level = 1;
        branch.isOpen = true;
        state.branches.add(branch);
        state.selectedStyle = p.style.name();
        state.markDirty();

        ShopBuilder.buildShop(p.world, p.origin, p.style, 1, branch.id);
        if (!player.getAbilities().creativeMode) {
            if (p.isBranchEgg) {
                for (int i = 0; i < player.getInventory().size(); i++) {
                    if (player.getInventory().getStack(i).isOf(ModItems.BRANCH_EGG)) {
                        player.getInventory().getStack(i).decrement(1);
                        break;
                    }
                }
            } else {
                removeAllStarterEggs(player, null);
            }
        }
        p.world.playSound(null, p.origin, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 1.5f, 1.0f);
        player.sendMessage(Text.literal("☕ Đã khai trương Chi Nhánh #" + branch.id + " (" + p.style.getDisplayName() + ")! Bấm chuột phải vào bảng MỞ/ĐÓNG trước cửa để điều khiển!").formatted(Formatting.GOLD, Formatting.BOLD), false);
        updateHud(state);
    }

    public static void cancelBuild(ServerPlayerEntity player) {
        if (PREVIEWS.remove(player.getUuid()) != null) {
            player.sendMessage(Text.literal("✖ Đã hủy vị trí căn quán!").formatted(Formatting.YELLOW), false);
        }
    }

    public static void tickServer(MinecraftServer server) {
        tickCounter++;
        ShopState state = ShopState.get(server);
        ServerWorld world = server.getOverworld();

        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            MONEY_BAR.addPlayer(p);
            if (!state.styleLocked && tickCounter % 5 == 0) {
                checkExclusiveEggPick(p, state);
            }
        }

        // Animation lật xoay 180 độ cho Bảng 3D MỞ/ĐÓNG
        Iterator<Map.Entry<UUID, SignFlipAnim>> sit = SIGN_FLIPS.entrySet().iterator();
        while (sit.hasNext()) {
            SignFlipAnim anim = sit.next().getValue();
            Entity ent = world.getEntity(anim.entityId);
            if (!(ent instanceof ArmorStandEntity stand) || !stand.isAlive()) {
                sit.remove();
                continue;
            }
            anim.tick++;
            float yaw = stand.getYaw() + 18.0f;
            stand.setYaw(yaw);
            stand.setHeadYaw(yaw);
            if (anim.tick == 5) {
                stand.equipStack(EquipmentSlot.HEAD, new ItemStack(anim.targetOpen ? ModItems.SIGN_OPEN : ModItems.SIGN_CLOSED));
            }
            if (anim.tick >= 10) {
                sit.remove();
            }
        }

        // Vẽ khung preview
        if (tickCounter % 4 == 0) {
            Iterator<Map.Entry<UUID, PendingPreview>> it = PREVIEWS.entrySet().iterator();
            while (it.hasNext()) {
                PendingPreview pv = it.next().getValue();
                pv.ttl -= 4;
                if (pv.ttl <= 0) { it.remove(); continue; }
                for (int x = -5; x <= 5; x += 2) {
                    for (int z = -7; z <= 8; z += 3) {
                        if (Math.abs(x) >= 4 || z <= -6 || z >= 7) {
                            pv.world.spawnParticles(PREVIEW_PARTICLE, pv.origin.getX() + x + 0.5, pv.origin.getY() + 0.3, pv.origin.getZ() + z + 0.5, 1, 0, 0, 0, 0);
                            pv.world.spawnParticles(PREVIEW_PARTICLE, pv.origin.getX() + x + 0.5, pv.origin.getY() + 3.8, pv.origin.getZ() + z + 0.5, 1, 0, 0, 0, 0);
                        }
                    }
                }
            }
        }

        if (state.branches.isEmpty()) return;

        long day = world.getTimeOfDay() / 24000L;
        if (day != state.lastDay) {
            state.lastDay = day;
            for (BranchData b : state.branches) b.customersToday = 0;
            state.markDirty();
            updateHud(state);
        }

        // Quản lý khách vào quán, Order, và Ở LẠI QUÁN không chạy lung tung
        if (tickCounter % 15 == 0) {
            Iterator<Map.Entry<UUID, CustomerOrder>> cit = CUSTOMERS.entrySet().iterator();
            while (cit.hasNext()) {
                Map.Entry<UUID, CustomerOrder> entry = cit.next();
                Entity ent = world.getEntity(entry.getKey());
                if (!(ent instanceof VillagerEntity villager) || !villager.isAlive()) {
                    cit.remove();
                    continue;
                }
                CustomerOrder order = entry.getValue();
                if (order.bought) {
                    // Đã mua xong -> Ở lại quán ngồi/đứng thưởng thức cà phê, không đi đâu hết!
                    order.stayTicks -= 15;
                    if (order.stayTicks <= 0) {
                        villager.setAiDisabled(false);
                        villager.setCustomName(Text.literal(order.npcName).formatted(Formatting.GRAY));
                        cit.remove();
                    }
                    continue;
                }

                BlockPos counterSpot = order.branchOrigin.add(0, 0, -2);
                double distSq = villager.squaredDistanceTo(counterSpot.getX() + 0.5, counterSpot.getY(), counterSpot.getZ() + 0.5);

                if (!order.hasOrdered) {
                    if (distSq <= 4.5) {
                        order.hasOrdered = true;
                        villager.getNavigation().stop();
                        villager.setAiDisabled(true); // Khóa AI tại quầy để không bao giờ chạy lung tung!
                        villager.getLookControl().lookAt(order.branchOrigin.getX() + 0.5, order.branchOrigin.getY() + 1.0, order.branchOrigin.getZ() + 0.5);
                        villager.setCustomName(order.vip
                                ? Text.literal("⭐ " + order.npcName + ": "Cho 1 Laura Coffee VIP!"").formatted(Formatting.GOLD, Formatting.BOLD)
                                : Text.literal("☕ " + order.npcName + ": "Cho 1 ly Laura Coffee!"").formatted(Formatting.AQUA));
                        villager.playSound(SoundEvents.ENTITY_VILLAGER_AMBIENT, 1.0f, 1.1f);
                        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                            p.sendMessage(Text.literal("🛎 Khách " + order.npcName + " đã vào quầy CN #" + order.branchId + " gọi nước!").formatted(Formatting.YELLOW), true);
                        }
                    } else {
                        villager.getNavigation().startMovingTo(counterSpot.getX() + 0.5, counterSpot.getY(), counterSpot.getZ() + 0.5, 0.75);
                    }
                }
            }
        }

        // Chỉ mời khách khi Chi nhánh đang MỞ CỬA (b.isOpen == true)
        for (BranchData b : state.branches) {
            if (!b.isOpen) continue;
            int maxCustomers = (b.level == 1 ? 3 : (b.level == 2 ? 7 : 14)) + (state.hasMarketing ? 3 : 0);

            if (tickCounter % 200 == 0 && b.customersToday < maxCustomers) {
                Box search = new Box(b.origin).expand(52);
                List<VillagerEntity> villagers = world.getEntitiesByClass(VillagerEntity.class, search,
                        v -> !v.isAiDisabled() && !CUSTOMERS.containsKey(v.getUuid()));
                if (!villagers.isEmpty()) {
                    VillagerEntity buyer = villagers.get(0);
                    boolean vip = RANDOM.nextInt(state.hasMarketing ? 4 : 8) == 0;
                    String npcName = VILLAGER_NAMES[RANDOM.nextInt(VILLAGER_NAMES.length)];
                    CUSTOMERS.put(buyer.getUuid(), new CustomerOrder(b.id, b.origin, npcName, vip));
                    buyer.setCustomName(Text.literal((vip ? "⭐ " : "🚶 ") + npcName + " (Đang vào CN #" + b.id + ")").formatted(vip ? Formatting.GOLD : Formatting.WHITE));
                    buyer.setCustomNameVisible(true);
                    BlockPos counterSpot = b.origin.add(0, 0, -2);
                    buyer.getNavigation().startMovingTo(counterSpot.getX() + 0.5, counterSpot.getY(), counterSpot.getZ() + 0.5, 0.75);
                    b.customersToday++;
                    state.markDirty();
                    updateHud(state);
                }
            }

            if (b.hasStaff && tickCounter % 50 == 0) {
                Box counterBox = new Box(b.origin.add(0, 0, -2)).expand(4.0);
                List<VillagerEntity> waiting = world.getEntitiesByClass(VillagerEntity.class, counterBox,
                        v -> {
                            CustomerOrder o = CUSTOMERS.get(v.getUuid());
                            return o != null && o.hasOrdered && !o.bought && o.branchId == b.id;
                        });
                if (!waiting.isEmpty()) {
                    completeSale(server, world, waiting.get(0), null);
                }
            }

            if (b.hasFactory && tickCounter % 600 == 0) {
                for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                    p.getInventory().insertStack(new ItemStack(ModItems.LAURA_COFFEE_PACKET, 1));
                    p.sendMessage(Text.literal("🏭 Chi nhánh #" + b.id + " vừa sản xuất +1 Gói Laura Coffee!").formatted(Formatting.GOLD), true);
                }
            }
        }
    }

    private static void checkExclusiveEggPick(ServerPlayerEntity player, ShopState state) {
        Item chosen = null;
        for (int i = 0; i < player.getInventory().size(); i++) {
            Item item = player.getInventory().getStack(i).getItem();
            if (item instanceof ShopEggItem egg && !egg.isBranchEgg()) {
                chosen = item;
                break;
            }
        }
        if (chosen != null) {
            state.styleLocked = true;
            state.selectedStyle = ((ShopEggItem) chosen).getStyle().name();
            state.markDirty();
            removeAllStarterEggs(player, chosen);
            player.sendMessage(Text.literal("✔ Đã chọn " + ((ShopEggItem) chosen).getStyle().getDisplayName() + "! 2 kiểu kia đã biến mất. Gõ 'da san sang' lên chat để tới làng!").formatted(Formatting.YELLOW), false);
        }
    }

    private static void removeAllStarterEggs(ServerPlayerEntity player, Item keep) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack st = player.getInventory().getStack(i);
            if (st.getItem() instanceof ShopEggItem egg && !egg.isBranchEgg() && st.getItem() != keep) {
                player.getInventory().setStack(i, ItemStack.EMPTY);
            }
        }
        ServerWorld world = player.getServerWorld();
        BlockPos pPos = player.getBlockPos();
        for (int x = -6; x <= 6; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -6; z <= 6; z++) {
                    if (world.getBlockEntity(pPos.add(x, y, z)) instanceof ChestBlockEntity chest) {
                        for (int s = 0; s < chest.size(); s++) {
                            if (chest.getStack(s).getItem() instanceof ShopEggItem egg && !egg.isBranchEgg()) {
                                chest.setStack(s, ItemStack.EMPTY);
                            }
                        }
                    }
                }
            }
        }
    }

    public static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity, EntityHitResult hitResult) {
        if (world.isClient || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp)) {
            return ActionResult.PASS;
        }

        // 1. Bấm chuột phải vào Bảng 3D MỞ/ĐÓNG trước cửa quán -> Chạy animation lật 180 độ!
        if (entity instanceof ArmorStandEntity stand && stand.hasCustomName() && stand.getCustomName().getString().contains("Bảng MỞ / ĐÓNG")) {
            BranchData b = findNearestBranch(sp.getServer(), stand.getBlockPos());
            if (b != null) {
                b.isOpen = !b.isOpen;
                ShopState.get(sp.getServer()).markDirty();
                SIGN_FLIPS.put(stand.getUuid(), new SignFlipAnim(stand.getUuid(), b.isOpen));
                stand.setCustomName(Text.literal((b.isOpen ? "🪧 ĐANG MỞ CỬA CN #" : "🪧 ĐÃ ĐÓNG CỬA CN #") + b.id + " (Chuột Phải)")
                        .formatted(b.isOpen ? Formatting.GREEN : Formatting.RED, Formatting.BOLD));
                world.playSound(null, stand.getBlockPos(), SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 1.0f, 1.1f);
                sp.sendMessage(Text.literal((b.isOpen ? "🟢 Đã MỞ CỬA Chi Nhánh #" : "🔴 Đã ĐÓNG CỬA Chi Nhánh #") + b.id + "!").formatted(b.isOpen ? Formatting.GREEN : Formatting.RED), true);
            }
            return ActionResult.SUCCESS;
        }

        if (!(entity instanceof VillagerEntity villager)) return ActionResult.PASS;

        // 2. Bấm vào Quản Lý sau quán
        if (villager.hasCustomName() && villager.getCustomName().getString().contains("Quản Lý")) {
            BranchData nearest = findNearestBranch(sp.getServer(), villager.getBlockPos());
            if (nearest != null) openUpgradeMenu(sp, nearest);
            return ActionResult.SUCCESS;
        }

        // 3. Bán cà phê cho khách đang đợi
        CustomerOrder order = CUSTOMERS.get(villager.getUuid());
        if (order != null && !order.bought && sp.getMainHandStack().isOf(ModItems.LAURA_COFFEE_CUP)) {
            if (!sp.getAbilities().creativeMode) sp.getMainHandStack().decrement(1);
            completeSale(sp.getServer(), (ServerWorld) world, villager, sp);
            return ActionResult.SUCCESS;
        }
        return ActionResult.PASS;
    }

    private static BranchData findNearestBranch(MinecraftServer server, BlockPos pos) {
        if (server == null) return null;
        ShopState state = ShopState.get(server);
        return state.branches.stream()
                .min(Comparator.comparingDouble(b -> b.origin.getSquaredDistance(pos)))
                .orElse(null);
    }

    private static void completeSale(MinecraftServer server, ServerWorld world, VillagerEntity villager, ServerPlayerEntity seller) {
        CustomerOrder order = CUSTOMERS.get(villager.getUuid());
        if (order == null || order.bought) return;
        order.bought = true;
        order.stayTicks = 400; // Ở lại quán thưởng thức cà phê 20 giây rồi mới xong!

        // Cho khách đi ra góc bàn bên trong/ngoài hiên quán ngồi chơi, KHÔNG chạy lung tung
        villager.setCustomName(Text.literal("☕ " + order.npcName + " (Đang uống cà phê)").formatted(Formatting.GREEN));
        villager.setCustomNameVisible(true);

        int reward = order.vip ? 75 : 25;
        int bills = order.vip ? 3 : 1;
        addMoney(server, reward);
        if (seller != null) {
            ItemStack bill = new ItemStack(ModItems.CASH_BILL, bills);
            if (!seller.getInventory().insertStack(bill)) seller.dropItem(bill, false);
            seller.sendMessage(Text.literal((order.vip ? "⭐ Phục vụ VIP " : "💵 Đã bán cho ") + order.npcName + " (+" + reward + " Xu)!").formatted(Formatting.GREEN), true);
        }
        world.spawnParticles(ParticleTypes.HEART, villager.getX(), villager.getY() + 1.8, villager.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
        world.playSound(null, villager.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.NEUTRAL, 1.0f, 1.2f);
    }

    private static void openUpgradeMenu(ServerPlayerEntity player, BranchData b) {
        ShopState state = ShopState.get(player.getServer());
        int upgCost = b.level == 1 ? 350 : 900;
        player.sendMessage(Text.literal("════ ⚙ QUẢN LÝ CHI NHÁNH #" + b.id + " (Quỹ: " + state.money + " Xu) ════").formatted(Formatting.GOLD, Formatting.BOLD), false);

        player.sendMessage(Text.literal("1. Nâng Cấp Quán -> Cấp " + (b.level + 1) + " (" + upgCost + " Xu) ")
                .append(btn(b.level >= 3 ? "[ TỐI ĐA ]" : "[ MUA ]", "/laurashop branch " + b.id + " upgrade")), false);
        player.sendMessage(Text.literal("2. Mua Máy Pha Siêu Tốc 5 Ly (250 Xu) ")
                .append(btn("[ MUA ]", "/laurashop branch " + b.id + " brewer")), false);
        player.sendMessage(Text.literal("3. Lắp Máy Sản Xuất Cà Phê (600 Xu) ")
                .append(btn(b.hasFactory ? "[ ĐÃ CÓ ]" : "[ MUA ]", "/laurashop branch " + b.id + " factory")), false);
        player.sendMessage(Text.literal("4. Thuê Nhân Viên Bán Hàng CN #" + b.id + " (450 Xu) ")
                .append(btn(b.hasStaff ? "[ ĐÃ THUÊ ]" : "[ THUÊ ]", "/laurashop branch " + b.id + " staff")), false);
        player.sendMessage(Text.literal("5. Thuê Bảo Vệ Đánh Quái CN #" + b.id + " (400 Xu) ")
                .append(btn(b.hasGuard ? "[ ĐÃ THUÊ ]" : "[ THUÊ ]", "/laurashop branch " + b.id + " guard")), false);
        player.sendMessage(Text.literal("6. Quảng Cáo Thu Hút Khách VIP (700 Xu) ")
                .append(btn(state.hasMarketing ? "[ ĐÃ BẬT ]" : "[ MUA ]", "/laurashop branch " + b.id + " marketing")), false);
        player.sendMessage(Text.literal("7. Mở Chi Nhánh Mới quanh làng (1200 Xu) ")
                .append(btn("[ MỞ CHI NHÁNH ]", "/laurashop branch " + b.id + " new_branch")), false);
    }

    private static MutableText btn(String label, String cmd) {
        return Text.literal(label).formatted(Formatting.GREEN, Formatting.BOLD)
                .styled(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
    }

    public static void handleBranchAction(ServerPlayerEntity player, int branchId, String action) {
        ShopState state = ShopState.get(player.getServer());
        BranchData b = state.branches.stream().filter(br -> br.id == branchId).findFirst().orElse(null);
        if (b == null) return;

        switch (action) {
            case "upgrade" -> {
                if (b.level >= 3) { player.sendMessage(Text.literal("✔ Chi nhánh #" + b.id + " đã đạt Cấp 3 (Biệt Thự 2 Tầng)!").formatted(Formatting.YELLOW), false); return; }
                int cost = b.level == 1 ? 350 : 900;
                if (state.money < cost) { player.sendMessage(Text.literal("✖ Cần " + cost + " Xu!").formatted(Formatting.RED), false); return; }
                state.money -= cost;
                b.level++;
                ShopBuilder.buildShop(player.getServerWorld(), b.origin, ShopStyle.valueOf(b.style), b.level, b.id);
                player.sendMessage(Text.literal("🎉 Đã nâng cấp Chi Nhánh #" + b.id + " lên Cấp " + b.level + " hoành tráng!").formatted(Formatting.GREEN, Formatting.BOLD), false);
            }
            case "brewer" -> {
                if (state.money < 250) { player.sendMessage(Text.literal("✖ Cần 250 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 250;
                player.getInventory().insertStack(new ItemStack(ModItems.COFFEE_BREWER_ITEM));
                player.sendMessage(Text.literal("⚙ Đã mua Máy Pha Siêu Tốc (Pha 5 ly cùng lúc, không tốn que & nước)!").formatted(Formatting.GREEN), false);
            }
            case "factory" -> {
                if (b.hasFactory) { player.sendMessage(Text.literal("✔ Đã có Máy Sản Xuất!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 600) { player.sendMessage(Text.literal("✖ Cần 600 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 600;
                b.hasFactory = true;
                player.sendMessage(Text.literal("🏭 Đã lắp Máy Sản Xuất cho Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "staff" -> {
                if (b.hasStaff) { player.sendMessage(Text.literal("✔ Đã có Nhân Viên!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 450) { player.sendMessage(Text.literal("✖ Cần 450 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 450;
                b.hasStaff = true;
                String sName = STAFF_NAMES[(b.id - 1) % STAFF_NAMES.length];
                VillagerEntity staff = EntityType.VILLAGER.create(player.getServerWorld());
                if (staff != null) {
                    staff.refreshPositionAndAngles(b.origin.getX() + 0.5, b.origin.getY(), b.origin.getZ() + 1.5, 0, 0);
                    staff.setAiDisabled(true);
                    staff.setInvulnerable(true);
                    staff.setVillagerData(staff.getVillagerData().withProfession(VillagerProfession.CLERIC));
                    staff.setCustomName(Text.literal("☕ " + sName + " - Pha Chế CN #" + b.id).formatted(Formatting.AQUA, Formatting.BOLD));
                    staff.setCustomNameVisible(true);
                    player.getServerWorld().spawnEntity(staff);
                }
                player.sendMessage(Text.literal("👨‍🍳 Đã thuê " + sName + " đứng quầy Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "guard" -> {
                if (b.hasGuard) { player.sendMessage(Text.literal("✔ Đã có Bảo Vệ!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 400) { player.sendMessage(Text.literal("✖ Cần 400 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 400;
                b.hasGuard = true;
                String gName = GUARD_NAMES[(b.id - 1) % GUARD_NAMES.length];
                IronGolemEntity guard = EntityType.IRON_GOLEM.create(player.getServerWorld());
                if (guard != null) {
                    guard.setPlayerCreated(true);
                    guard.refreshPositionAndAngles(b.origin.getX() + 0.5, b.origin.getY(), b.origin.getZ() - 5.5, 0, 0);
                    guard.setCustomName(Text.literal("🛡 " + gName + " - Bảo Vệ CN #" + b.id).formatted(Formatting.BLUE, Formatting.BOLD));
                    guard.setCustomNameVisible(true);
                    player.getServerWorld().spawnEntity(guard);
                }
                player.sendMessage(Text.literal("🛡 Đã thuê Bảo Vệ " + gName + " gác trước Chi Nhánh #" + b.id + "!").formatted(Formatting.GREEN), false);
            }
            case "marketing" -> {
                if (state.hasMarketing) { player.sendMessage(Text.literal("✔ Đã bật Quảng Cáo!").formatted(Formatting.YELLOW), false); return; }
                if (state.money < 700) { player.sendMessage(Text.literal("✖ Cần 700 Xu!").formatted(Formatting.RED), false); return; }
                state.money -= 700;
                state.hasMarketing = true;
                player.sendMessage(Text.literal("📢 Đã chạy Quảng Cáo thu hút Khách VIP!").formatted(Formatting.GREEN), false);
            }
            case "new_branch" -> {
                if (state.money < 1200) { player.sendMessage(Text.literal("✖ Cần 1200 Xu để mở Chi Nhánh Mới!").formatted(Formatting.RED), false); return; }
                state.money -= 1200;
                player.getInventory().insertStack(new ItemStack(ModItems.BRANCH_EGG));
                player.sendMessage(Text.literal("🏪 Đã mua Giấy Phép Chi Nhánh Mới!").formatted(Formatting.GOLD, Formatting.BOLD), false);
            }
        }
        state.markDirty();
        updateHud(state);
    }

    public static void addMoney(MinecraftServer server, int delta) {
        if (server == null) return;
        ShopState state = ShopState.get(server);
        state.money += delta;
        state.markDirty();
        updateHud(state);
    }

    private static void updateHud(ShopState state) {
        int totalToday = state.branches.stream().mapToInt(b -> b.customersToday).sum();
        MONEY_BAR.setName(Text.literal("💰 Quỹ: " + state.money + " Xu  |  🏪 Chi nhánh: " + state.branches.size() + "  |  👥 Khách hôm nay: " + totalToday)
                .formatted(Formatting.GOLD, Formatting.BOLD));
    }

    private static class PendingPreview {
        final ServerWorld world;
        final BlockPos origin;
        final ShopStyle style;
        final boolean isBranchEgg;
        int ttl;

        PendingPreview(ServerWorld world, BlockPos origin, ShopStyle style, boolean isBranchEgg, int ttl) {
            this.world = world;
            this.origin = origin;
            this.style = style;
            this.isBranchEgg = isBranchEgg;
            this.ttl = ttl;
        }
    }

    private static class CustomerOrder {
        final int branchId;
        final BlockPos branchOrigin;
        final String npcName;
        final boolean vip;
        boolean hasOrdered = false;
        boolean bought = false;
        int stayTicks = 0;

        CustomerOrder(int branchId, BlockPos branchOrigin, String npcName, boolean vip) {
            this.branchId = branchId;
            this.branchOrigin = branchOrigin;
            this.npcName = npcName;
            this.vip = vip;
        }
    }

    private static class SignFlipAnim {
        final UUID entityId;
        final boolean targetOpen;
        int tick = 0;

        SignFlipAnim(UUID entityId, boolean targetOpen) {
            this.entityId = entityId;
            this.targetOpen = targetOpen;
        }
    }
}
