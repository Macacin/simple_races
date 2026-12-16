package net.simpleraces.director;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Server-side location scouting for scene sets: {@code /locate} a biome or structure, then rank anchor candidates
 * around it. Modes: {@code land} (flat dry ground), {@code water} (flat sea floor at a wanted depth) and
 * {@code cave} (a flat cave floor with headroom). The set footprint is a box relative to the anchor; optional probes
 * (camera positions that must be open) and sight lines (camera to subject) come straight from the scene's camera keys.
 */
final class Scout {
    private Scout() {}

    private record Probe(Vec3 rel, String want) {}

    private record Sight(Vec3 from, Vec3 to) {}

    private static final class Cand {
        final BlockPos anchor;
        double score;
        final JsonObject stats = new JsonObject();

        Cand(BlockPos anchor, double score) {
            this.anchor = anchor;
            this.score = score;
        }
    }

    static JsonObject run(MinecraftServer server, JsonObject op) {
        ServerPlayer p = ServerBridge.actor(server);
        String dim = Scene.str(op, "dimension", "minecraft:overworld");
        ServerLevel level = ServerBridge.level(server, dim);
        String mode = Scene.str(op, "mode", "land");
        int radius = op.has("radius") ? op.get("radius").getAsInt() : 40;
        int count = op.has("count") ? op.get("count").getAsInt() : 3;
        String biome = Scene.str(op, "biome", null);
        String structure = Scene.str(op, "structure", null);
        // Footprint relative to the anchor: [minDx, minDz, maxDx, maxDz] (inclusive).
        int[] box = {-6, -6, 6, 6};
        if (op.has("box")) {
            JsonArray b = op.getAsJsonArray("box");
            for (int i = 0; i < 4; i++) box[i] = b.get(i).getAsInt();
        }
        JsonObject out = new JsonObject();

        BlockPos center;
        if (op.has("at")) {
            center = BlockPos.containing(Scene.vec(op.get("at"), p.position()));
        } else {
            if (biome == null && structure == null) throw new IllegalArgumentException("scout needs biome, structure or at");
            // The vanilla /locate internals, called directly: Async Locator makes the command reply later.
            BlockPos from = BlockPos.containing(Scene.vec(op.get("from"), p.position()));
            long t0 = System.currentTimeMillis();
            if (biome != null) {
                ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, ResourceLocation.parse(biome));
                if (mode.equals("cave")) {
                    var found = level.findClosestBiome3d(h -> h.is(key), from, 6400, 32, 64);
                    if (found == null) {
                        out.addProperty("error", "biome not found within 6400 blocks");
                        return out;
                    }
                    center = found.getFirst();
                } else {
                    // Vanilla's 3D search also matches biomes that only exist high in the air (the climate "depth"
                    // changes with Y), so land/water sets search the biome at the predicted surface instead.
                    int skip = op.has("skip") ? op.get("skip").getAsInt() : 0;
                    center = findSurfaceBiome(level, key, from, op.has("searchRadius") ? op.get("searchRadius").getAsInt() : 5000, skip);
                    if (center == null) {
                        out.addProperty("error", "surface biome not found");
                        return out;
                    }
                }
            } else {
                var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
                var holder = registry.getHolder(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.parse(structure)));
                if (holder.isEmpty()) throw new IllegalArgumentException("unknown structure " + structure);
                var found = level.getChunkSource().getGenerator()
                        .findNearestMapStructure(level, HolderSet.direct(holder.get()), from, 100, false);
                if (found == null) {
                    out.addProperty("error", "structure not found");
                    return out;
                }
                center = found.getFirst();
                if (center.getY() <= level.getMinBuildHeight() + 1) {
                    center = new BlockPos(center.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            center.getX(), center.getZ()), center.getZ());
                }
            }
            out.addProperty("locateMs", System.currentTimeMillis() - t0);
            out.addProperty("distance", (int) Math.sqrt(center.distSqr(from)));
        }
        out.add("center", arr(center));
        ResourceKey<Biome> biomeKey = biome == null ? null : ResourceKey.create(Registries.BIOME, ResourceLocation.parse(biome));

        int pad = Math.max(Math.max(-box[0], box[2]), Math.max(-box[1], box[3])) + 6;
        for (int cx = (center.getX() - radius - pad) >> 4; cx <= (center.getX() + radius + pad) >> 4; cx++) {
            for (int cz = (center.getZ() - radius - pad) >> 4; cz <= (center.getZ() + radius + pad) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }

        List<Probe> probes = new ArrayList<>();
        if (op.has("probes")) {
            for (JsonElement e : op.getAsJsonArray("probes")) {
                JsonObject o = e.getAsJsonObject();
                probes.add(new Probe(Scene.vec(o.get("pos"), Vec3.ZERO), Scene.str(o, "want", "open")));
            }
        }
        List<Sight> sights = new ArrayList<>();
        if (op.has("sight")) {
            for (JsonElement e : op.getAsJsonArray("sight")) {
                JsonArray a = e.getAsJsonArray();
                sights.add(new Sight(Scene.vec(a.get(0), Vec3.ZERO), Scene.vec(a.get(1), Vec3.ZERO)));
            }
        }

        List<Cand> cands = switch (mode) {
            case "cave" -> cave(level, center, radius, box, biomeKey, op);
            case "water" -> water(level, center, radius, box, biomeKey, op);
            default -> land(level, center, radius, box, biomeKey, op);
        };
        out.addProperty("considered", cands.size());
        // Probes and sight lines are expensive: only for the best flat candidates.
        cands.sort(Comparator.comparingDouble(c -> c.score));
        List<Cand> top = new ArrayList<>(cands.subList(0, Math.min(cands.size(), 80)));
        for (Cand c : top) {
            Vec3 base = new Vec3(c.anchor.getX() + 0.5, c.anchor.getY(), c.anchor.getZ() + 0.5);
            int badProbes = 0;
            for (Probe pr : probes) {
                if (!probeOk(level, BlockPos.containing(base.add(pr.rel)), pr.want)) badProbes++;
            }
            int blocked = 0;
            for (Sight s : sights) {
                BlockHitResult hit = level.clip(new ClipContext(base.add(s.from), base.add(s.to), ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceToSqr(base.add(s.to)) > 0.36) blocked++;
            }
            c.score += badProbes * 25.0 + blocked * 12.0;
            c.stats.addProperty("badProbes", badProbes);
            c.stats.addProperty("blockedSight", blocked);
        }
        top.sort(Comparator.comparingDouble(c -> c.score));
        JsonArray list = new JsonArray();
        List<Cand> picked = new ArrayList<>();
        int sep = Math.max(8, Math.max(box[2] - box[0], box[3] - box[1]));
        for (Cand c : top) {
            boolean near = false;
            for (Cand q : picked) {
                if (Math.abs(q.anchor.getX() - c.anchor.getX()) < sep && Math.abs(q.anchor.getZ() - c.anchor.getZ()) < sep) near = true;
            }
            if (near) continue;
            picked.add(c);
            JsonObject o = new JsonObject();
            o.add("anchor", arr(c.anchor));
            o.addProperty("score", Math.round(c.score * 10.0) / 10.0);
            for (var e : c.stats.entrySet()) o.add(e.getKey(), e.getValue());
            o.addProperty("biome", level.getBiome(c.anchor).unwrapKey().map(k -> k.location().toString()).orElse("?"));
            list.add(o);
            if (picked.size() >= count) break;
        }
        out.add("candidates", list);
        if (!picked.isEmpty() && op.has("tp") && op.get("tp").getAsBoolean()) {
            BlockPos a = picked.get(0).anchor;
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(level, a.getX() + 0.5, a.getY(), a.getZ() + 0.5, p.getYRot(), 0F);
        }
        return out;
    }

    /**
     * Spiral search for a column whose biome AT THE SURFACE matches. Cheap noise-biome samples at a few heights
     * pre-filter the columns; only those get the (noise-based, no chunk generation) surface height estimate.
     * {@code skip} ignores the first N matches that lie at least 400 blocks apart (to try other patches).
     */
    private static BlockPos findSurfaceBiome(ServerLevel level, ResourceKey<Biome> key, BlockPos from, int radius, int skip) {
        var source = level.getChunkSource();
        var gen = source.getGenerator();
        var randomState = source.randomState();
        var sampler = randomState.sampler();
        var biomes = gen.getBiomeSource();
        if (biomes.possibleBiomes().stream().noneMatch(h -> h.is(key))) return null;
        int step = 24;
        int sea = gen.getSeaLevel();
        int[] probeYs = {sea, sea + 16, sea + 40, sea + 80};
        List<BlockPos> hits = new ArrayList<>();
        for (BlockPos.MutableBlockPos off : BlockPos.spiralAround(BlockPos.ZERO, radius / step,
                net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH)) {
            int x = from.getX() + off.getX() * step, z = from.getZ() + off.getZ() * step;
            int qx = net.minecraft.core.QuartPos.fromBlock(x), qz = net.minecraft.core.QuartPos.fromBlock(z);
            boolean maybe = false;
            for (int y : probeYs) {
                if (biomes.getNoiseBiome(qx, net.minecraft.core.QuartPos.fromBlock(y), qz, sampler).is(key)) {
                    maybe = true;
                    break;
                }
            }
            if (!maybe) continue;
            int surface = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
            if (!biomes.getNoiseBiome(qx, net.minecraft.core.QuartPos.fromBlock(surface), qz, sampler).is(key)) continue;
            // Prefer the middle of a patch: the biome must also hold 24 blocks around.
            int good = 0;
            for (int[] d : new int[][]{{24, 0}, {-24, 0}, {0, 24}, {0, -24}}) {
                int sx = x + d[0], sz = z + d[1];
                int sy = gen.getBaseHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
                if (biomes.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(sx), net.minecraft.core.QuartPos.fromBlock(sy),
                        net.minecraft.core.QuartPos.fromBlock(sz), sampler).is(key)) good++;
            }
            if (good < 3) continue;
            BlockPos hit = new BlockPos(x, surface, z);
            boolean far = true;
            for (BlockPos h : hits) if (h.distSqr(hit) < 400 * 400) far = false;
            if (!far) continue;
            if (hits.size() >= skip) return hit;
            hits.add(hit);
        }
        return null;
    }

    // ---- land: flat, dry ground in the biome, little canopy, no tall walls right around the footprint ----

    private static List<Cand> land(ServerLevel level, BlockPos c, int r, int[] box, ResourceKey<Biome> biome, JsonObject op) {
        double allowWet = op.has("allowWet") ? op.get("allowWet").getAsDouble() : 0.0;
        int ring = 3;
        int lo = Math.min(box[0], box[1]) - ring, hi = Math.max(box[2], box[3]) + ring;
        int n = 2 * (r + Math.max(-lo, hi)) + 1;
        int x0 = c.getX() - n / 2, z0 = c.getZ() - n / 2;
        int[][] h = new int[n][n];
        int[][] canopy = new int[n][n];
        boolean[][] wet = new boolean[n][n];
        boolean[][] inBiome = new boolean[n][n];
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int x = x0 + i, z = z0 + k;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                h[i][k] = y;
                canopy[i][k] = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - y;
                BlockState top = level.getBlockState(mp.set(x, y - 1, z));
                wet[i][k] = !top.getFluidState().isEmpty();
                inBiome[i][k] = biome == null || level.getBiome(mp.set(x, y, z)).is(biome);
            }
        }
        List<Cand> out = new ArrayList<>();
        int half = n / 2;
        for (int ai = -r; ai <= r; ai += 2) {
            for (int ak = -r; ak <= r; ak += 2) {
                int ci = half + ai, ck = half + ak;
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, wetN = 0, bio = 0, can = 0, area = 0;
                long sum = 0;
                int[] hist = new int[16];
                int histBase = h[ci][ck] - 8;
                for (int dx = box[0]; dx <= box[2]; dx++) {
                    for (int dz = box[1]; dz <= box[3]; dz++) {
                        int y = h[ci + dx][ck + dz];
                        min = Math.min(min, y);
                        max = Math.max(max, y);
                        sum += y;
                        area++;
                        if (wet[ci + dx][ck + dz]) wetN++;
                        if (inBiome[ci + dx][ck + dz]) bio++;
                        if (canopy[ci + dx][ck + dz] > 2) can++;
                        int hb = y - histBase;
                        if (hb >= 0 && hb < 16) hist[hb]++;
                    }
                }
                double biomeFrac = bio / (double) area;
                double wetFrac = wetN / (double) area;
                if (biomeFrac < 0.7 || wetFrac > allowWet + 1e-9) continue;
                double mean = sum / (double) area;
                int spikes = 0;
                for (int dx = box[0] - ring; dx <= box[2] + ring; dx++) {
                    for (int dz = box[1] - ring; dz <= box[3] + ring; dz++) {
                        boolean inside = dx >= box[0] && dx <= box[2] && dz >= box[1] && dz <= box[3];
                        if (!inside && h[ci + dx][ck + dz] > mean + 3) spikes++;
                    }
                }
                int modeY = h[ci][ck];
                int best = -1;
                for (int i = 0; i < 16; i++) {
                    if (hist[i] > best) {
                        best = hist[i];
                        modeY = histBase + i;
                    }
                }
                double dist = Math.sqrt(ai * (double) ai + ak * (double) ak);
                double score = (max - min) * 8.0 + Math.max(0, max - min - 2) * 20.0 + wetFrac * 30.0 + (1 - biomeFrac) * 40.0
                        + can * 30.0 / area + spikes * 0.8 + dist * 0.05;
                Cand cand = new Cand(new BlockPos(x0 + ci, modeY, z0 + ck), score);
                cand.stats.addProperty("relief", max - min);
                cand.stats.addProperty("wet", round2(wetFrac));
                cand.stats.addProperty("inBiome", round2(biomeFrac));
                cand.stats.addProperty("canopy", round2(can / (double) area));
                cand.stats.addProperty("wallCols", spikes);
                out.add(cand);
            }
        }
        return out;
    }

    // ---- water: flat sea floor at a wanted depth ----

    private static List<Cand> water(ServerLevel level, BlockPos c, int r, int[] box, ResourceKey<Biome> biome, JsonObject op) {
        int minDepth = 5, maxDepth = 14;
        if (op.has("depth")) {
            minDepth = op.getAsJsonArray("depth").get(0).getAsInt();
            maxDepth = op.getAsJsonArray("depth").get(1).getAsInt();
        }
        int lo = Math.min(box[0], box[1]), hi = Math.max(box[2], box[3]);
        int n = 2 * (r + Math.max(-lo, hi)) + 1;
        int x0 = c.getX() - n / 2, z0 = c.getZ() - n / 2;
        int[][] floor = new int[n][n];
        int[][] depth = new int[n][n];
        boolean[][] inBiome = new boolean[n][n];
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int x = x0 + i, z = z0 + k;
                int f = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                int s = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                floor[i][k] = f;
                boolean water = !level.getBlockState(mp.set(x, s - 1, z)).getFluidState().isEmpty();
                depth[i][k] = water ? s - f : 0;
                inBiome[i][k] = biome == null || level.getBiome(mp.set(x, f, z)).is(biome);
            }
        }
        List<Cand> out = new ArrayList<>();
        int half = n / 2;
        for (int ai = -r; ai <= r; ai += 2) {
            for (int ak = -r; ak <= r; ak += 2) {
                int ci = half + ai, ck = half + ak;
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, bad = 0, bio = 0, area = 0;
                for (int dx = box[0]; dx <= box[2]; dx++) {
                    for (int dz = box[1]; dz <= box[3]; dz++) {
                        int f = floor[ci + dx][ck + dz];
                        int d = depth[ci + dx][ck + dz];
                        min = Math.min(min, f);
                        max = Math.max(max, f);
                        area++;
                        if (d < minDepth || d > maxDepth) bad++;
                        if (inBiome[ci + dx][ck + dz]) bio++;
                    }
                }
                double badFrac = bad / (double) area;
                double biomeFrac = bio / (double) area;
                if (badFrac > 0.25 || biomeFrac < 0.6) continue;
                double dist = Math.sqrt(ai * (double) ai + ak * (double) ak);
                double score = (max - min) * 6.0 + badFrac * 60.0 + (1 - biomeFrac) * 30.0 + dist * 0.05;
                Cand cand = new Cand(new BlockPos(x0 + ci, floor[ci][ck], z0 + ck), score);
                cand.stats.addProperty("relief", max - min);
                cand.stats.addProperty("depth", depth[ci][ck]);
                cand.stats.addProperty("surfaceY", floor[ci][ck] + depth[ci][ck]);
                cand.stats.addProperty("offDepth", round2(badFrac));
                cand.stats.addProperty("inBiome", round2(biomeFrac));
                out.add(cand);
            }
        }
        return out;
    }

    // ---- cave: a flat floor (solid below, air above) with headroom, at one level ----

    private static List<Cand> cave(ServerLevel level, BlockPos c, int r, int[] box, ResourceKey<Biome> biome, JsonObject op) {
        int headroom = op.has("headroom") ? op.get("headroom").getAsInt() : 4;
        int dy = op.has("dy") ? op.get("dy").getAsInt() : 20;
        int lo = Math.min(box[0], box[1]), hi = Math.max(box[2], box[3]);
        int n = 2 * (r + Math.max(-lo, hi)) + 1;
        int x0 = c.getX() - n / 2, z0 = c.getZ() - n / 2;
        int yMin = Math.max(level.getMinBuildHeight() + 1, c.getY() - dy);
        int yMax = Math.min(level.getMaxBuildHeight() - headroom - 1, c.getY() + dy);
        int ny = yMax - yMin + 1;
        // floorAt[y][i][k]: solid at y-1 and `headroom` open blocks from y up.
        boolean[][][] floorAt = new boolean[ny][n][n];
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int x = x0 + i, z = z0 + k;
                int open = 0;
                for (int y = yMax + headroom; y >= yMin - 1; y--) {
                    BlockState st = level.getBlockState(mp.set(x, y, z));
                    boolean isOpen = st.isAir() || (st.getCollisionShape(level, mp).isEmpty() && st.getFluidState().isEmpty());
                    if (!isOpen && open >= headroom && y + 1 <= yMax && y + 1 >= yMin && st.isSolidRender(level, mp)) {
                        floorAt[y + 1 - yMin][i][k] = true;
                    }
                    open = isOpen ? open + 1 : 0;
                }
            }
        }
        List<Cand> out = new ArrayList<>();
        int half = n / 2;
        for (int yi = 0; yi < ny; yi++) {
            for (int ai = -r; ai <= r; ai += 2) {
                for (int ak = -r; ak <= r; ak += 2) {
                    int ci = half + ai, ck = half + ak;
                    int hits = 0, near = 0, area = 0;
                    for (int dx = box[0]; dx <= box[2]; dx++) {
                        for (int dz = box[1]; dz <= box[3]; dz++) {
                            area++;
                            if (floorAt[yi][ci + dx][ck + dz]) hits++;
                            else if ((yi > 0 && floorAt[yi - 1][ci + dx][ck + dz]) || (yi + 1 < ny && floorAt[yi + 1][ci + dx][ck + dz])) near++;
                        }
                    }
                    double frac = (hits + near * 0.5) / area;
                    if (frac < 0.6) continue;
                    BlockPos a = new BlockPos(x0 + ci, yMin + yi, z0 + ck);
                    if (biome != null && !level.getBiome(a).is(biome)) continue;
                    double dist = Math.sqrt(ai * (double) ai + ak * (double) ak + (a.getY() - c.getY()) * (double) (a.getY() - c.getY()));
                    Cand cand = new Cand(a, (1 - frac) * 60.0 + dist * 0.05);
                    cand.stats.addProperty("floor", round2(hits / (double) area));
                    cand.stats.addProperty("nearFloor", round2(near / (double) area));
                    out.add(cand);
                }
            }
        }
        return out;
    }

    private static boolean probeOk(ServerLevel level, BlockPos pos, String want) {
        BlockState st = level.getBlockState(pos);
        boolean fluid = !st.getFluidState().isEmpty();
        boolean open = st.isAir() || (st.getCollisionShape(level, pos).isEmpty() && !st.isSolidRender(level, pos));
        return switch (want) {
            case "air" -> st.isAir();
            case "water" -> fluid;
            case "solid" -> st.isSolidRender(level, pos);
            default -> open;
        };
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static JsonArray arr(BlockPos p) {
        JsonArray a = new JsonArray();
        a.add(p.getX());
        a.add(p.getY());
        a.add(p.getZ());
        return a;
    }
}
