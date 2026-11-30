package com.bluetruefire.aibuilder;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.state.property.Properties;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.ToIntBiFunction;

/**
 * Universal architecture grammar. It intentionally knows nothing about named civilizations.
 * The profile is derived from the player's natural-language description by BuilderEngine.
 */
final class ArchitecturePlanner {
    private final BiConsumer<BlockPos, BlockState> place;
    private final BiConsumer<BlockPos, BlockState> air;
    private final ToIntBiFunction<Integer, Integer> terrainHeight;
    private final BlockState bannerOverride;
    private final int harborFacing;
    private final int harborDistance;
    private final int worldSeaLevel;

    ArchitecturePlanner(BiConsumer<BlockPos, BlockState> place, BiConsumer<BlockPos, BlockState> air) {
        this(place, air, (x, z) -> 64, null, 0, -1, 63);
    }

    ArchitecturePlanner(BiConsumer<BlockPos, BlockState> place, BiConsumer<BlockPos, BlockState> air,
                        ToIntBiFunction<Integer, Integer> terrainHeight) {
        this(place, air, terrainHeight, null, 0, -1, 63);
    }

    ArchitecturePlanner(BiConsumer<BlockPos, BlockState> place, BiConsumer<BlockPos, BlockState> air,
                        ToIntBiFunction<Integer, Integer> terrainHeight, BlockState bannerOverride) {
        this(place, air, terrainHeight, bannerOverride, 0, -1, 63);
    }

    ArchitecturePlanner(BiConsumer<BlockPos, BlockState> place, BiConsumer<BlockPos, BlockState> air,
                        ToIntBiFunction<Integer, Integer> terrainHeight, BlockState bannerOverride, int harborFacing) {
        this(place, air, terrainHeight, bannerOverride, harborFacing, -1, 63);
    }

    ArchitecturePlanner(BiConsumer<BlockPos, BlockState> place, BiConsumer<BlockPos, BlockState> air,
                        ToIntBiFunction<Integer, Integer> terrainHeight, BlockState bannerOverride, int harborFacing, int harborDistance) {
        this(place,air,terrainHeight,bannerOverride,harborFacing,harborDistance,63);
    }

    ArchitecturePlanner(BiConsumer<BlockPos, BlockState> place, BiConsumer<BlockPos, BlockState> air,
                        ToIntBiFunction<Integer, Integer> terrainHeight, BlockState bannerOverride, int harborFacing, int harborDistance, int worldSeaLevel) {
        this.place = place;
        this.air = air;
        this.terrainHeight = terrainHeight;
        this.bannerOverride = bannerOverride;
        this.harborFacing = harborFacing;
        this.harborDistance = harborDistance;
        this.worldSeaLevel = worldSeaLevel;
    }

    private int surfaceY(int x, int z, int fallback) {
        try { return terrainHeight.applyAsInt(x, z); }
        catch (RuntimeException ignored) { return fallback; }
    }

    void build(BlockPos o, BuildProfile p) { buildSingle(o, p); }

    void build(BlockPos o, BuildProfile p, String description) {
        if (!RegionalLayoutPlanner.isRegionalRequest(description)) {
            if (RegionalLayoutPlanner.isUnderwaterRequest(description)) {
                buildStandaloneUnderwater(o, p);
            } else if (BuildProfile.isSingleStructureRequest(description)) {
                buildStandaloneStructure(o, p, description);
            } else {
                buildSingle(o, p);
            }
            return;
        }
        buildRegional(o, p, description);
    }

    /** Build one requested structure without silently generating a town around it. */
    private void buildStandaloneStructure(BlockPos origin, BuildProfile p, String description) {
        String t = description.toLowerCase(Locale.ROOT);
        Palette m = paletteFor(p);
        if (bannerOverride != null) m = m.withBanner(bannerOverride);
        int x = origin.getX(), z = origin.getZ();
        int y = surfaceY(x, z, origin.getY());
        BlockPos base = new BlockPos(x, y, z);
        int scale = p.largeArchitecture() ? 2 : 1;

        if (containsAny(t, "bridge")) {
            buildStandaloneBridge(base, Math.max(24, Math.min(160, p.radius())), m);
        } else if (containsAny(t, "lighthouse", "watchtower", "tower", "observatory")) {
            int r = p.largeArchitecture() ? 7 : 4;
            tower(base, r, Math.max(14, Math.min(48, p.radius() / 2)), m);
            if (containsAny(t, "lighthouse")) for (int yy=8; yy<=12; yy++) ring(base, y+yy, r+1, 1, m.glass);
        } else if (containsAny(t, "castle", "fortress", "keep", "gatehouse", "barracks", "arena", "prison", "correctional facility")) {
            int r = Math.max(12, Math.min(60, (p.radius() / 3) * scale));
            fortress(base, r, m, p);
            tower(base.add(0, 0, 0), Math.max(5, r / 3), Math.max(16, r + 10), m);
            if (containsAny(t, "prison", "correctional facility")) {
                prisonCell(base.add(-8, 1, 8), m, 2);
                prisonCell(base.add(1, 1, 8), m, 3);
                prisonCell(base.add(-8, 1, 16), m, 1);
                prisonCell(base.add(1, 1, 16), m, 0);
                room(base.add(-12, 1, -12), 10, 7, 5, m);
            }
        } else if (containsAny(t, "cathedral", "temple", "palace", "monument", "statue", "church")) {
            landmark(base, Math.max(10, Math.min(36, p.radius() / 3)), m, p);
            if (containsAny(t, "cathedral", "temple", "palace", "church")) {
                int w = Math.max(8, Math.min(18, p.radius() / 5));
                house(base, w, w * 2 / 3, Math.max(9, w), m, 1, p);
            }
        } else {
            int w = p.largeArchitecture() ? 10 : 6;
            int d = p.largeArchitecture() ? 9 : 6;
            int h = p.largeArchitecture() ? 9 : 6;
            house(base, w, d, h, m, 0, p);
            if (containsAny(t, "barn", "warehouse", "stable", "workshop", "blacksmith", "armory", "armoury")) {
                place.accept(base.add(-2, 1, 1), state("barrel"));
                place.accept(base.add(2, 1, 1), state("chest"));
                if (containsAny(t, "blacksmith", "workshop", "armory", "armoury")) {
                    place.accept(base.add(0, 1, 2), state("anvil"));
                    place.accept(base.add(1, 1, 2), state("smithing_table"));
                }
                if (containsAny(t, "barn", "stable")) place.accept(base.add(0, 1, -2), state("hay_block"));
            } else if (containsAny(t, "library")) {
                for (int dx=-2; dx<=2; dx+=2) for (int dz=-2; dz<=2; dz+=2)
                    place.accept(base.add(dx, 1, dz), state("bookshelf"));
            } else if (containsAny(t, "inn", "tavern")) {
                for (int dx=-2; dx<=2; dx+=2) place.accept(base.add(dx, 1, 2), state("barrel"));
            }
        }
        if (p.portal()) portalLandmark(base.add(0, 1, Math.max(8, p.radius() / 8)), m);
        lighting(base, y, Math.min(24, Math.max(10, p.radius() / 3)), m, p);
    }

    private Palette paletteFor(BuildProfile profile) {
        return profile.flammableOnly() ? Palette.flammable(profile.style()) : Palette.from(profile.style());
    }

    private boolean containsAny(String text, String... values) {
        for (String value : values) if (text.contains(value)) return true;
        return false;
    }

    private void buildStandaloneBridge(BlockPos base, int span, Palette m) {
        int halfWidth = 4;
        for (int x=-span/2; x<=span/2; x++) {
            int deckY = base.getY() + (int)Math.round(3.0 * (1.0 - Math.pow((2.0*x)/span, 2)));
            for (int z=-halfWidth; z<=halfWidth; z++) {
                place.accept(new BlockPos(base.getX()+x, deckY, base.getZ()+z), m.road);
                if (Math.abs(z)==halfWidth && x%4==0) place.accept(new BlockPos(base.getX()+x, deckY+1, base.getZ()+z), m.fence);
            }
            if (x%8==0) place.accept(new BlockPos(base.getX()+x, deckY-1, base.getZ()), m.stone);
        }
    }

    private void buildStandaloneUnderwater(BlockPos origin, BuildProfile profile) {
        Palette m=paletteFor(profile); if(bannerOverride!=null)m=m.withBanner(bannerOverride);
        boolean artificial=harborFacing<0 || harborDistance<0;
        int waterTopY=worldSeaLevel>=0?worldSeaLevel:origin.getY()+1;
        int siteSurface=surfaceY(origin.getX(),origin.getZ(),origin.getY());
        int floorY=artificial?waterTopY-30:siteSurface-1;
        if(artificial) artificialOcean(origin,floorY,waterTopY,profile.radius(),m);
        BlockPos seabed=new BlockPos(origin.getX(),floorY+1,origin.getZ());
        ArchitecturePlanner underwater=new ArchitecturePlanner(place,air,(x,z)->floorY+1,bannerOverride,harborFacing<0?0:harborFacing);
        underwater.glassAtrium(seabed,Math.min(28,Math.max(16,profile.radius()/5)),m);
        underwater.buildSingle(seabed,profile);
    }

    private void buildRegional(BlockPos origin, BuildProfile outer, String description) {
        RegionalLayoutPlanner.Layout layout = RegionalLayoutPlanner.solve(description, harborFacing, outer.radius(), harborDistance);
        Palette palette = paletteFor(outer);
        if (bannerOverride != null) palette = palette.withBanner(bannerOverride);
        Palette m = palette;
        Map<RegionalLayoutPlanner.Role, BlockPos> positions = new java.util.EnumMap<>(RegionalLayoutPlanner.Role.class);
        for (RegionalLayoutPlanner.Site site : layout.sites()) {
            int x = origin.getX() + site.dx(), z = origin.getZ() + site.dz();
            int y = surfaceY(x, z, origin.getY());
            if (site.role() == RegionalLayoutPlanner.Role.HOLLOW || site.role() == RegionalLayoutPlanner.Role.PRISON) y = 0;
            BlockPos center = new BlockPos(x, y, z);
            positions.put(site.role(), center);
        }

        if (layout.layeredCapital()) {
            BlockPos capital = positions.getOrDefault(RegionalLayoutPlanner.Role.CAPITAL, origin);
            buildLayeredCapital(capital, outer, m);
        }
        // A layered capital is only a different way to build the CAPITAL role. It must not
        // suppress the other requested settlements; older code accidentally skipped farms and
        // underwater cities whenever the capital used stacked tiers.
        for (RegionalLayoutPlanner.Site site : layout.sites()) {
            if (site.role() == RegionalLayoutPlanner.Role.HOLLOW || site.role() == RegionalLayoutPlanner.Role.PRISON) continue;
            if (layout.layeredCapital() && site.role() == RegionalLayoutPlanner.Role.CAPITAL) continue;
            BlockPos center = positions.get(site.role());
            BuildProfile local = regionalProfile(site, outer);
            if (site.role() == RegionalLayoutPlanner.Role.UNDERWATER_SETTLEMENT) {
                int waterTopY=worldSeaLevel>=0?worldSeaLevel:center.getY()+1;
                int floorY = layout.needsArtificialOcean() ? waterTopY-30 : center.getY()-1;
                BlockPos seabed = new BlockPos(center.getX(), floorY + 1, center.getZ());
                if (layout.needsArtificialOcean()) artificialOcean(center, floorY, waterTopY, site.radius(), m);
                ArchitecturePlanner underwater = new ArchitecturePlanner(place, air, (x, z) -> floorY + 1, bannerOverride, layout.coastFacing(), -1, worldSeaLevel);
                underwater.glassAtrium(seabed, Math.min(28, Math.max(16, site.radius() / 5)), m);
                underwater.buildSingle(seabed, local);
            } else {
                ArchitecturePlanner localPlanner = new ArchitecturePlanner(place, air, terrainHeight, bannerOverride, harborFacing, harborDistance, worldSeaLevel);
                localPlanner.buildSingle(center, local);
                if (site.role() == RegionalLayoutPlanner.Role.FARMING_SETTLEMENT) buildFarmFields(center, site.radius(), m);
            }
        }

        if (layout.needsRiver()) {
            BlockPos farm = positions.get(RegionalLayoutPlanner.Role.FARMING_SETTLEMENT);
            BlockPos capital = positions.getOrDefault(RegionalLayoutPlanner.Role.CAPITAL, origin);
            if (farm != null) buildRiverBetween(capital, farm, outer, m);
        }
        BlockPos hollow = positions.get(RegionalLayoutPlanner.Role.HOLLOW);
        BlockPos prison = positions.get(RegionalLayoutPlanner.Role.PRISON);
        if (hollow != null) buildHollow(hollow, m, outer);
        if (prison != null) buildPrison(prison, m);
        if (hollow != null && prison != null) buildReinforcedTunnel(hollow, prison, m);
    }

    private BuildProfile regionalProfile(RegionalLayoutPlanner.Site site, BuildProfile outer) {
        boolean capital = site.role() == RegionalLayoutPlanner.Role.CAPITAL;
        boolean farm = site.role() == RegionalLayoutPlanner.Role.FARMING_SETTLEMENT;
        boolean underwater = site.role() == RegionalLayoutPlanner.Role.UNDERWATER_SETTLEMENT;
        String style = capital ? outer.style() : site.style();
        return new BuildProfile(site.radius(), Math.max(4, site.buildings()), style, true,
                capital || farm, true, capital, capital, false, false, false, outer.portal(),
                true, !underwater, capital, outer.flammableOnly(), outer.forbidEnd(),
                outer.preserveExisting(), outer.seed() + site.role().ordinal() * 7919);
    }

    private void buildLayeredCapital(BlockPos origin, BuildProfile outer, Palette m) {
        int y = origin.getY();
        BlockState grass = state("grass_block");
        disc(origin, y + 10, 250, grass, m.trim);
        BuildProfile first = new BuildProfile(250, 450, outer.style(), true, false, true, false, false, false, false, false, outer.portal(), true, true, false, outer.flammableOnly(), outer.forbidEnd(), outer.preserveExisting(), outer.seed());
        new ArchitecturePlanner(place, air, (x,z)->y+11, bannerOverride, harborFacing, harborDistance, worldSeaLevel).buildSingle(origin.add(0,10,0), first);
        disc(origin, y + 20, 175, grass, m.trim);
        BuildProfile second = new BuildProfile(175, 120, outer.style(), true, false, true, false, false, false, false, false, false, true, true, false, outer.flammableOnly(), outer.forbidEnd(), outer.preserveExisting(), outer.seed()+1);
        new ArchitecturePlanner(place, air, (x,z)->y+21, bannerOverride, harborFacing, harborDistance, worldSeaLevel).buildSingle(origin.add(0,20,0), second);
        for(int i=0;i<50;i++) {
            double angle=(Math.PI*2*i)/25.0;
            boolean upper=i>=25; int radius=upper?145:225; int levelY=upper?y+21:y+11;
            BlockPos shopPos=new BlockPos(origin.getX()+(int)Math.round(Math.cos(angle)*radius),levelY,origin.getZ()+(int)Math.round(Math.sin(angle)*radius));
            shop(shopPos,4,3,5+(i%3),m,i,upper?second:first);
        }
        disc(origin, y + 30, 75, grass, m.trim);
        BuildProfile third = new BuildProfile(75, 24, outer.style(), true, false, true, false, true, false, false, false, false, true, false, true, outer.flammableOnly(), outer.forbidEnd(), outer.preserveExisting(), outer.seed()+2);
        new ArchitecturePlanner(place, air, (x,z)->y+31, bannerOverride, harborFacing, harborDistance, worldSeaLevel).buildSingle(origin.add(0,30,0), third);
        fortress(origin.add(0,31,0), 18, m, third);
        elevatorShaft(origin.add(-150,10,25), 20, m);
        elevatorShaft(origin.add(150,10,25), 20, m);
        // A single broad north-facing stair run connects all three tiers.
        BlockState stair = state("stone_brick_stairs");
        for (int z = -250; z <= -75; z++) {
            int yy = z <= -175 ? y + 10 + (int)((z + 250) / 7.5) : y + 20 + (int)((z + 175) / 10.0);
            for (int x = -5; x <= 5; x++) place.accept(new BlockPos(origin.getX()+x, yy, origin.getZ()+z), stair);
        }
    }

    private void elevatorShaft(BlockPos base, int height, Palette m) {
        for(int y=0;y<=height;y++) {
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
                if(x==-2 || x==2 || z==-2 || z==2) place.accept(base.add(x,y,z),m.glass);
                else place.accept(base.add(x,y,z),state("air"));
            }
            place.accept(base.add(-2,y,0),m.obsidian);
            place.accept(base.add(2,y,0),m.stone);
            if(y%5==0) for(int x=-1;x<=1;x++) place.accept(base.add(x,y,1),m.wood);
        }
        place.accept(base.add(0,0,0),state("smooth_stone"));
        place.accept(base.add(0,height,0),state("smooth_stone"));
    }

    private void artificialOcean(BlockPos center, int floorY, int waterTopY, int radius, Palette m) {
        long rr = (long)radius * radius;
        BlockState water = state("water");
        for (int dx=-radius; dx<=radius; dx++) {
            long x2=(long)dx*dx; if (x2>rr) continue;
            int zLimit=(int)Math.floor(Math.sqrt(rr-x2));
            for (int dz=-zLimit; dz<=zLimit; dz++) {
                int x=center.getX()+dx,z=center.getZ()+dz;
                place.accept(new BlockPos(x,floorY,z),m.stone);
                for(int yy=floorY+1;yy<=waterTopY;yy++) place.accept(new BlockPos(x,yy,z),water);
            }
        }
    }

    private void glassAtrium(BlockPos seabed, int radius, Palette m) {
        // A walkable, air-filled hemispherical atrium inside the underwater settlement.
        for (int h=0; h<=radius; h++) {
            int outer=(int)Math.floor(Math.sqrt((long)radius*radius-(long)h*h));
            int inner=Math.max(0,outer-2);
            for(int x=-outer;x<=outer;x++) for(int z=-outer;z<=outer;z++) {
                long d=(long)x*x+(long)z*z;
                if(d<=(long)outer*outer && d>=(long)inner*inner) place.accept(seabed.add(x,h,z),m.glass);
                else if(d<(long)inner*inner) place.accept(seabed.add(x,h,z),state("air"));
            }
        }
    }

    private void buildFarmFields(BlockPos center, int radius, Palette m) {
        BlockState farmland=state("farmland"), crop=state("wheat"), water=state("water");
        if(crop.contains(Properties.AGE_7)) crop=crop.with(Properties.AGE_7,7);
        int[][] offsets={{-1,-1},{1,-1},{-1,1},{1,1}};
        for(int field=0;field<offsets.length;field++) {
            int ox=center.getX()+offsets[field][0]*Math.min(48,radius/2), oz=center.getZ()+offsets[field][1]*Math.min(48,radius/2);
            int half=18;
            for(int x=-half;x<=half;x++) for(int z=-half;z<=half;z++) {
                int wx=ox+x,wz=oz+z, y=surfaceY(wx,wz,center.getY());
                if(Math.floorMod(x,8)==0) { place.accept(new BlockPos(wx,y-1,wz),water); place.accept(new BlockPos(wx,y,wz),state("air")); }
                else { place.accept(new BlockPos(wx,y-1,wz),farmland); place.accept(new BlockPos(wx,y,wz),crop); }
            }
            for(int x=-half-1;x<=half+1;x++) { place.accept(new BlockPos(ox+x,center.getY(),oz-half-1),m.fence); place.accept(new BlockPos(ox+x,center.getY(),oz+half+1),m.fence); }
            for(int z=-half-1;z<=half+1;z++) { place.accept(new BlockPos(ox-half-1,center.getY(),oz+z),m.fence); place.accept(new BlockPos(ox+half+1,center.getY(),oz+z),m.fence); }
        }
    }

    private void buildRiverBetween(BlockPos capital, BlockPos farm, BuildProfile outer, Palette m) {
        int dx=Integer.compare(farm.getX(),capital.getX()), dz=Integer.compare(farm.getZ(),capital.getZ());
        int distance=Math.max(Math.abs(farm.getX()-capital.getX()),Math.abs(farm.getZ()-capital.getZ()));
        int longitudinal=Math.max(1, Math.min(distance-1, (250 + (distance-150))/2));
        int cx=capital.getX()+dx*longitudinal, cz=capital.getZ()+dz*longitudinal;
        int px=-dz, pz=dx;
        BlockState water=state("water"), airState=state("air");
        for(int along=-175;along<=175;along++) for(int across=-25;across<=24;across++) {
            int x=cx+px*along+dx*across,z=cz+pz*along+dz*across;
            int y=surfaceY(x,z,capital.getY());
            for(int h=0;h<3;h++) place.accept(new BlockPos(x,y-1+h,z),water);
            for(int h=3;h<=5;h++) place.accept(new BlockPos(x,y-1+h,z),airState);
        }
    }

    private void buildHollow(BlockPos center, Palette m, BuildProfile outer) {
        int floor=-55, radius=64, ceiling=floor+28;
        fill(new BlockPos(center.getX()-radius,floor+1,center.getZ()-radius),new BlockPos(center.getX()+radius,ceiling-1,center.getZ()+radius),state("air"));
        disc(new BlockPos(center.getX(),floor,center.getZ()),floor,radius,m.stone,m.trim);
        // Uneven cave ceiling with glow-lichen accents.
        for(int x=-radius;x<=radius;x+=2) for(int z=-radius;z<=radius;z+=2) {
            if((long)x*x+(long)z*z>(long)radius*radius) continue;
            int yy=ceiling-Math.floorMod(x*7+z*11,7);
            place.accept(new BlockPos(center.getX()+x,yy,center.getZ()+z),m.stone);
            if(Math.floorMod(x+z,5)==0) place.accept(new BlockPos(center.getX()+x,yy-1,center.getZ()+z),state("glow_lichen"));
            if(Math.floorMod(x*3+z,13)==0) {
                BlockState berries=state("cave_vines");
                if(berries.contains(Properties.BERRIES)) berries=berries.with(Properties.BERRIES,true);
                place.accept(new BlockPos(center.getX()+x,yy-1,center.getZ()+z),berries);
            }
        }
        BuildProfile houses=new BuildProfile(42,24,"underground fortress",true,false,true,false,false,false,false,false,false,true,false,false,outer.flammableOnly(),outer.forbidEnd(),outer.preserveExisting(),outer.seed()+88);
        new ArchitecturePlanner(place,air,(x,z)->floor+1,bannerOverride,harborFacing,harborDistance,worldSeaLevel).buildSingle(new BlockPos(center.getX(),floor+1,center.getZ()),houses);
        fortress(new BlockPos(center.getX()-24,floor+1,center.getZ()-24),30,m,houses);
        room(new BlockPos(center.getX()+20,floor+1,center.getZ()+8),28,20,7,m);
        // 20 chairs around a long council table.
        fill(new BlockPos(center.getX()+14,floor+2,center.getZ()+7),new BlockPos(center.getX()+26,floor+2,center.getZ()+9),m.wood);
        for(int i=0;i<10;i++) { place.accept(new BlockPos(center.getX()+14+i,floor+2,center.getZ()+5),state("spruce_stairs")); place.accept(new BlockPos(center.getX()+14+i,floor+2,center.getZ()+11),state("spruce_stairs")); }
        room(new BlockPos(center.getX()-30,floor+1,center.getZ()+20),16,14,6,m);
        room(new BlockPos(center.getX()-30,floor+1,center.getZ()-20),16,14,6,m);
        room(new BlockPos(center.getX()+28,floor+1,center.getZ()-24),12,10,5,m);
        room(new BlockPos(center.getX()+28,floor+1,center.getZ()-2),12,10,5,m);
        // Armory and workshop/storage backbone.
        room(new BlockPos(center.getX()-42,floor+1,center.getZ()),20,16,8,m);
        for(int x=-16;x<=16;x+=4) for(int z=-12;z<=12;z+=6) {
            int wx=center.getX()-42+x,wz=center.getZ()+z;
            place.accept(new BlockPos(wx,floor+1,wz),m.barrel);
            place.accept(new BlockPos(wx+1,floor+1,wz),state("anvil"));
            if(Math.floorMod(x+z,8)==0) place.accept(new BlockPos(wx+2,floor+1,wz),state("smithing_table"));
            if(Math.floorMod(x-z,10)==0) place.accept(new BlockPos(wx+3,floor+1,wz),state("grindstone"));
        }
        for(int i=0;i<16;i++) place.accept(new BlockPos(center.getX()+35,floor+1,center.getZ()-35+i*2),m.lantern);
    }

    private void room(BlockPos b, int w, int d, int h, Palette m) {
        shell(b,w,d,h,m.stone);
        fill(b.add(-w+1,1,-d+1),b.add(w-1,h-1,d-1),state("air"));
        fill(b.add(-w+1,0,-d+1),b.add(w-1,0,d-1),m.floor);
        fill(b.add(-w+1,h,-d+1),b.add(w-1,h,d-1),m.roof);
        door(b.add(0,1,-d),state("iron_door"));
    }

    private void buildPrison(BlockPos center, Palette m) {
        int radius=200;
        int[] floors={-55,-45,-35,-25};
        for(int level=0;level<floors.length;level++) {
            int y=floors[level];
            // Four large floors with a 400 x 400-block outer footprint.
            fill(new BlockPos(center.getX()-radius,y,center.getZ()-radius),new BlockPos(center.getX()+radius,y,center.getZ()+radius),m.stone);
            for(int h=1;h<=9;h++) {
                for(int x=-radius;x<=radius;x++) {
                    place.accept(new BlockPos(center.getX()+x,y+h,center.getZ()-radius),m.obsidian);
                    place.accept(new BlockPos(center.getX()+x,y+h,center.getZ()+radius),m.obsidian);
                    if(Math.abs(x)<radius) { place.accept(new BlockPos(center.getX()+x,y+h,center.getZ()-radius+1),m.stone); place.accept(new BlockPos(center.getX()+x,y+h,center.getZ()+radius-1),m.stone); }
                }
                for(int z=-radius;z<=radius;z++) {
                    place.accept(new BlockPos(center.getX()-radius,y+h,center.getZ()+z),m.obsidian);
                    place.accept(new BlockPos(center.getX()+radius,y+h,center.getZ()+z),m.obsidian);
                    if(Math.abs(z)<radius) { place.accept(new BlockPos(center.getX()-radius+1,y+h,center.getZ()+z),m.stone); place.accept(new BlockPos(center.getX()+radius-1,y+h,center.getZ()+z),m.stone); }
                }
            }
            for(int z=-60;z<=60;z+=6) {
                prisonCell(center.add(-8,y+1,z),m,level);
                prisonCell(center.add(3,y+1,z),m,level);
            }
            // Separate checkpoint gates at the entrance to every level.
            room(center.add(-12,y+1,-90),12,8,5,m);
            place.accept(center.add(0,y+2,-90),state("iron_bars"));
        }
    }

    private void prisonCell(BlockPos b, Palette m, int level) {
        // Interior dimensions are 5 x 5 x 3. The outer ring is reinforced; bars form the visible front.
        fill(b.add(0,0,0),b.add(6,0,6),m.stone);
        for(int y=1;y<=3;y++) for(int x=0;x<=6;x++) { place.accept(b.add(x,y,0),m.stone); place.accept(b.add(x,y,6),m.stone); }
        for(int y=1;y<=3;y++) for(int z=1;z<=5;z++) { place.accept(b.add(0,y,z),m.stone); place.accept(b.add(6,y,z),m.stone); }
        for(int x=1;x<=5;x++) for(int z=1;z<=5;z++) for(int y=1;y<=3;y++) place.accept(b.add(x,y,z),state("air"));
        for(int y=1;y<=3;y++) for(int x=1;x<=5;x++) place.accept(b.add(x,y,0),state("iron_bars"));
        if(level>=2) place.accept(b.add(1,1,1),m.obsidian);
    }

    private void buildReinforcedTunnel(BlockPos hollow, BlockPos prison, Palette m) {
        int dx=Integer.compare(prison.getX(),hollow.getX()), dz=Integer.compare(prison.getZ(),hollow.getZ());
        int distance=Math.max(Math.abs(prison.getX()-hollow.getX()),Math.abs(prison.getZ()-hollow.getZ()));
        for(int i=0;i<=distance;i++) {
            int x=hollow.getX()+dx*i,z=hollow.getZ()+dz*i;
            place.accept(new BlockPos(x,-48,z),m.stone);
            for(int side=-2;side<=2;side++) {
                int wx=x+(dx==0?side:0), wz=z+(dz==0?side:0);
                place.accept(new BlockPos(wx,-47,wz),m.obsidian);
                place.accept(new BlockPos(wx,-41,wz),m.obsidian);
                for(int y=-46;y<=-42;y++) place.accept(new BlockPos(wx,y,wz),state("air"));
            }
        }
    }

    private void buildSingle(BlockPos o, BuildProfile p) {
        Palette m = paletteFor(p);
        if (bannerOverride != null) m = m.withBanner(bannerOverride);
        int r = p.radius();
        int y = o.getY();

        // Do not pave the entire footprint: that consumed millions of blocks before any
        // buildings could be placed. Use terrain-following roads and a perimeter instead.
        terrainRing(o, r - 2, 2, m.road, y);
        if (p.roads()) {
            roadOnTerrain(o, r - 4, m.road, true, 0, y);
            roadOnTerrain(o, r - 4, m.road, false, 0, y);
            if (r >= 80) for (int i = -2; i <= 2; i++) {
                roadOnTerrain(o, r - 8, m.road, true, i, y);
                roadOnTerrain(o, r - 8, m.road, false, i, y);
            }
        }

        int homes = Math.max(4, Math.min(p.buildings(), 1800));
        // A jittered grid keeps building footprints apart; the previous spiral often stacked
        // multiple houses on the same coordinates in dense plans.
        int spacing = p.largeArchitecture() ? 28 : 20;
        List<int[]> lots = new ArrayList<>();
        int edge = Math.max(12, r - (p.largeArchitecture() ? 12 : 9));
        for (int gx = -edge; gx <= edge; gx += spacing) {
            for (int gz = -edge; gz <= edge; gz += spacing) {
                if ((long)gx * gx + (long)gz * gz > (long)edge * edge) continue;
                if (p.roads() && (Math.abs(gx) <= (r >= 80 ? 8 : 3) || Math.abs(gz) <= (r >= 80 ? 8 : 3))) continue;
                if ((p.plaza() || p.landmark()) && Math.abs(gx) < 18 && Math.abs(gz) < 18) continue;
                int jx = Math.floorMod(gx * 31 + gz * 17 + p.seed(), 3) - 1;
                int jz = Math.floorMod(gz * 29 + gx * 13 + p.seed(), 3) - 1;
                lots.add(new int[]{gx + jx, gz + jz});
            }
        }
        lots.sort(Comparator.comparingLong(a -> (long)a[0] * a[0] + (long)a[1] * a[1]));
        for (int i = 0; i < Math.min(homes, lots.size()); i++) {
            int x = lots.get(i)[0], z = lots.get(i)[1];
            int w = 5 + Math.floorMod(i * 5 + p.seed(), p.largeArchitecture() ? 8 : 5);
            int d = 5 + Math.floorMod(i * 7 + p.seed(), p.largeArchitecture() ? 7 : 5);
            int h = 6 + Math.floorMod(i * 11 + p.seed(), p.largeArchitecture() ? 9 : (p.radius() >= 150 ? 5 : 6));
            int lotY = surfaceY(o.getX() + x, o.getZ() + z, y);
            house(new BlockPos(o.getX() + x, lotY, o.getZ() + z), w, d, h, m, i, p);
        }

        if (p.commercial()) {
            int shops = Math.max(2, Math.min(p.buildings() / 8 + 1, 80));
            for (int i = 0; i < shops; i++) {
                double a = i * 2.3999632297 + 0.4;
                int rr = Math.max(8, r / 2);
                int x = (int)Math.round(Math.cos(a) * rr), z = (int)Math.round(Math.sin(a) * rr);
                int lotY = surfaceY(o.getX() + x, o.getZ() + z, y);
                shop(new BlockPos(o.getX() + x, lotY, o.getZ() + z), 5 + i % 4, 4 + i % 3, 5 + i % 3, m, i, p);
            }
        }

        int centerY = surfaceY(o.getX(), o.getZ(), y);
        BlockPos center = new BlockPos(o.getX(), centerY, o.getZ());
        if (p.plaza()) plaza(center, Math.max(5, Math.min(14, r / 14)), m);
        if (p.fortified()) fortress(new BlockPos(o.getX(), centerY, o.getZ() - Math.min(80, r / 3)), Math.max(8, Math.min(36, r / 5)), m, p);
        if (p.landmark()) landmark(center, Math.max(7, Math.min(32, r / 10)), m, p);
        if (p.harbor()) harbor(center, r, m, p);
        if (p.mountain()) mountainCitadel(center, centerY, r, m, p);
        if (p.underground()) { int undergroundRadius = Math.max(12, Math.min(64, r / 3)); undergroundEntrances(center, centerY, undergroundRadius, m); cavern(center, centerY - Math.min(40, Math.max(12, r / 4)), undergroundRadius, m); }
        if (p.portal()) portalLandmark(center.add(0, 2, 0), m);

        // Automatic lighting is placed at sampled terrain height rather than one flat Y.
        lighting(center, centerY, r, m, p);
        landscaping(center, centerY, r, m, p);
    }


    private void terrainRing(BlockPos o, int radius, int thickness, BlockState state, int fallbackY) {
        int innerRadius = Math.max(0, radius - thickness);
        long outer = (long) radius * radius;
        long inner = (long) innerRadius * innerRadius;
        for (int x = -radius; x <= radius; x++) {
            long x2 = (long) x * x;
            if (x2 > outer) continue;
            int outerZ = (int) Math.floor(Math.sqrt(outer - x2));
            int innerZ = x2 >= inner ? -1 : (int) Math.floor(Math.sqrt(inner - x2));
            for (int z = innerZ + 1; z <= outerZ; z++) {
                terrainPlace(o, x, z, state, fallbackY);
                if (z != 0) terrainPlace(o, x, -z, state, fallbackY);
            }
        }
    }

    private void terrainPlace(BlockPos o, int dx, int dz, BlockState state, int fallbackY) {
        int x = o.getX() + dx, z = o.getZ() + dz;
        place.accept(new BlockPos(x, surfaceY(x, z, fallbackY), z), state);
    }

    private void roadOnTerrain(BlockPos o, int radius, BlockState state, boolean ns, int offset, int fallbackY) {
        if (ns) {
            for (int z = -2; z <= 2; z++) for (int x = -radius; x <= radius; x++) {
                int wx = o.getX() + x, wz = o.getZ() + z + offset;
                place.accept(new BlockPos(wx, surfaceY(wx, wz, fallbackY), wz), state);
            }
        } else {
            for (int x = -2; x <= 2; x++) for (int z = -radius; z <= radius; z++) {
                int wx = o.getX() + x + offset, wz = o.getZ() + z;
                place.accept(new BlockPos(wx, surfaceY(wx, wz, fallbackY), wz), state);
            }
        }
    }

    private void house(BlockPos b, int w, int d, int h, Palette m, int variant, BuildProfile p) {
        // Upscale skinny footprints so every home reads as a real building, not a 3x3 box.
        w = Math.max(w, 4 + (variant % 3));
        d = Math.max(d, 4 + ((variant / 2) % 3));
        h = Math.max(h, 5 + (variant % 4));
        if (p.largeArchitecture()) {
            w = Math.max(w, 7);
            d = Math.max(d, 7);
            h = Math.max(h, 8);
        }
        int style = Math.floorMod(variant + p.seed(), 4);
        // Foundation / plinth
        fill(b.add(-w, -1, -d), b.add(w, -1, d), m.stone);
        fill(b.add(-w + 1, 0, -d + 1), b.add(w - 1, 0, d - 1), m.floor);
        // Outer shell + clear interior volume
        shell(b, w, d, h, m.wall);
        fill(b.add(-w + 1, 1, -d + 1), b.add(w - 1, h - 1, d - 1), state("air"));
        // Floor slabs for multi-story
        if (h >= 7) fill(b.add(-w + 1, h / 2, -d + 1), b.add(w - 1, h / 2, d - 1), m.wood);
        if (h >= 11) fill(b.add(-w + 1, (h * 2) / 3, -d + 1), b.add(w - 1, (h * 2) / 3, d - 1), m.wood);
        // Corner pillars for depth
        for (int yy = 0; yy <= h; yy++) {
            place.accept(b.add(-w, yy, -d), m.trim);
            place.accept(b.add(w, yy, -d), m.trim);
            place.accept(b.add(-w, yy, d), m.trim);
            place.accept(b.add(w, yy, d), m.trim);
        }
        // Windows on all four sides
        for (int x = -w + 2; x <= w - 2; x += 2) {
            window(b.add(x, 2, -d), m.glass);
            window(b.add(x, 2, d), m.glass);
            if (h > 6) {
                window(b.add(x, h - 2, -d), m.glass);
                window(b.add(x, h - 2, d), m.glass);
            }
        }
        for (int z = -d + 2; z <= d - 2; z += 2) {
            window(b.add(-w, 2, z), m.glass);
            window(b.add(w, 2, z), m.glass);
            if (h > 6) {
                window(b.add(-w, h - 2, z), m.glass);
                window(b.add(w, h - 2, z), m.glass);
            }
        }
        // Front door + stoop
        door(b.add(0, 1, -d), m.door);
        place.accept(b.add(0, 0, -d - 1), m.stone);
        place.accept(b.add(-1, 0, -d - 1), m.stone);
        place.accept(b.add(1, 0, -d - 1), m.stone);
        // Gable / stepped roof (silhouette matters more than a flat lid)
        gableRoof(b, w, d, h, m, style);
        if (variant % 2 == 0) chimney(b.add(w - 2, h + 2, d - 2), 3 + variant % 3, m);
        // Interior hints so the shell is not empty
        if (w >= 5 && d >= 5) {
            place.accept(b.add(-w + 2, 1, d - 2), m.barrel);
            place.accept(b.add(w - 2, 1, d - 2), m.wood);
            if (p.decorations()) placeIfAir(b.add(0, 1, d - 2), m.lantern);
        }
        detail(b, w, d, h, m, variant, p);
    }

    /** Pitched roof: style 0/1 long-axis gable, 2 pyramid step, 3 overhang hip-ish. */
    private void gableRoof(BlockPos b, int w, int d, int h, Palette m, int style) {
        int peak = h + 1 + Math.max(2, Math.min(w, d) / 2);
        if (style == 0 || style == 1) {
            boolean alongX = style == 0;
            int span = alongX ? w : d;
            for (int layer = 0; layer <= span + 1; layer++) {
                int y = h + 1 + layer;
                int inset = layer;
                if (alongX) {
                    fill(b.add(-w + inset, y, -d - 1), b.add(w - inset, y, d + 1), m.roof);
                } else {
                    fill(b.add(-w - 1, y, -d + inset), b.add(w + 1, y, d - inset), m.roof);
                }
            }
        } else if (style == 2) {
            for (int layer = 0; layer <= Math.min(w, d); layer++) {
                fill(b.add(-w + layer, h + 1 + layer, -d + layer), b.add(w - layer, h + 1 + layer, d - layer), m.roof);
            }
        } else {
            fill(b.add(-w - 1, h + 1, -d - 1), b.add(w + 1, h + 1, d + 1), m.roof);
            fill(b.add(-w + 1, h + 2, -d + 1), b.add(w - 1, h + 2, d - 1), m.roof);
            fill(b.add(-w + 2, h + 3, -d + 2), b.add(w - 2, h + 3, d - 2), m.roof);
        }
        // Ridge beam
        if (style <= 1) line(b.add(0, peak, -d), b.add(0, peak, d), m.trim);
    }

    private void shop(BlockPos b, int w, int d, int h, Palette m, int variant, BuildProfile p) {
        w = Math.max(w, 5);
        d = Math.max(d, 5);
        h = Math.max(h, 5);
        fill(b.add(-w, -1, -d), b.add(w, -1, d), m.stone);
        shell(b, w, d, h, m.wall);
        fill(b.add(-w + 1, 0, -d + 1), b.add(w - 1, 0, d - 1), m.floor);
        fill(b.add(-w + 1, 1, -d + 1), b.add(w - 1, h - 1, d - 1), state("air"));
        // Storefront: wide windows + awning slabs
        for (int x = -w + 1; x <= w - 1; x++) window(b.add(x, 2, -d), m.glass);
        fill(b.add(-w, 3, -d - 1), b.add(w, 3, -d - 1), m.slab);
        door(b.add(0, 1, -d), m.door);
        for (int z = -d + 2; z <= d - 2; z += 2) {
            window(b.add(-w, 2, z), m.glass);
            window(b.add(w, 2, z), m.glass);
        }
        gableRoof(b, w, d, h, m, 2);
        place.accept(b.add(-w + 2, 1, -d + 2), m.barrel);
        place.accept(b.add(w - 2, 1, -d + 2), m.barrel);
        detail(b, w, d, h, m, variant + 17, p);
    }

    private void detail(BlockPos b, int w, int d, int h, Palette m, int variant, BuildProfile p) {
        if (!p.decorations()) return;
        placeIfAir(b.add(-w - 1, 1, -d - 1), m.planter);
        placeIfAir(b.add(w + 1, 1, -d - 1), m.planter);
        placeIfAir(b.add(-w - 1, 1, d + 1), m.flower);
        placeIfAir(b.add(w + 1, 1, d + 1), m.flower);
        placeIfAir(b.add(w + 1, 2, -d), m.lantern);
        placeIfAir(b.add(-w - 1, 2, -d), m.lantern);
        if (variant % 3 == 0) placeIfAir(b.add(w + 1, 3, d - 1), m.banner);
        // Path stub from door
        place.accept(b.add(0, -1, -d - 2), m.road);
        place.accept(b.add(0, -1, -d - 3), m.road);
    }

    private void fortress(BlockPos b, int r, Palette m, BuildProfile p) {
        ring(b, b.getY(), r, 3, m.wall);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            tower(b.add((int)Math.round(Math.cos(a) * r), 0, (int)Math.round(Math.sin(a) * r)), 3, 10 + i % 5, m);
        }
    }

    private void landmark(BlockPos b, int r, Palette m, BuildProfile p) {
        tower(b, Math.max(4, r / 2), Math.max(12, r + 8), m);
        for (int y = 2; y < r + 8; y += 3) ring(b, b.getY() + y, Math.max(2, r / 2 + 1), 1, m.trim);
    }

    private void harbor(BlockPos o, int r, Palette m, BuildProfile p) {
        int span = Math.max(8, Math.min(96, r / 2));
        int facing = harborFacing < 0 ? 0 : harborFacing;
        int dockStart = Math.max(4, Math.min(r / 3, r - 12));
        int dockLength = Math.max(4, Math.min(20, r - dockStart - 3));
        for (int lateral = -span; lateral <= span; lateral += 6) {
            for (int forward = dockStart; forward <= dockStart + 4; forward++) {
                for (int side = lateral; side <= lateral + 2; side++) {
                    place.accept(harborPos(o, forward, 0, side, facing), m.wood);
                }
            }
            for (int forward = dockStart + 2; forward <= dockStart + dockLength; forward += 5) {
                place.accept(harborPos(o, forward, 1, lateral, facing), m.fence);
            }
        }
        int ships = Math.max(3, Math.min(50, p.buildings() / 20));
        int shipForward = Math.min(dockStart + 12, r - 4);
        for (int i = 0; i < ships; i++) {
            int lateral = -span + 3 + (i * 7) % Math.max(8, span * 2 - 5);
            ship(o, shipForward, lateral, facing, m, i);
        }
    }

    private BlockPos harborPos(BlockPos origin, int forward, int vertical, int lateral, int facing) {
        return switch (Math.floorMod(facing, 4)) {
            case 1 -> origin.add(-lateral, vertical, forward);
            case 2 -> origin.add(-forward, vertical, -lateral);
            case 3 -> origin.add(lateral, vertical, -forward);
            default -> origin.add(forward, vertical, lateral);
        };
    }

    private void ship(BlockPos origin, int forward, int lateral, int facing, Palette m, int variant) {
        for (int x = -3; x <= 3; x++) for (int z = -1; z <= 3; z++)
            place.accept(harborPos(origin, forward + x, 0, lateral + z, facing), m.wood);
        for (int x = -2; x <= 2; x++) for (int z = 0; z <= 2; z++)
            place.accept(harborPos(origin, forward + x, 1, lateral + z, facing), m.wood);
        for (int y = 2; y <= 7; y++) place.accept(harborPos(origin, forward, y, lateral + 1, facing), m.fence);
        for (int x = -3; x <= 3; x++) for (int y = 3; y <= 6 + variant % 2; y++)
            place.accept(harborPos(origin, forward + x, y, lateral + 1, facing), m.sail);
    }

    private void mountainCitadel(BlockPos o, int y, int r, Palette m, BuildProfile p) {
        int localRadius = Math.max(12, Math.min(96, r / 2));
        int h = Math.max(12, Math.min(32, localRadius / 3));
        for (int yy = 0; yy < h; yy++) {
            int rr = Math.max(4, localRadius - yy * Math.max(1, localRadius / (h * 2)));
            disc(o, y + yy, rr, m.stone, m.edge);
        }
        fortress(o.add(0, h, 0), Math.max(8, localRadius / 6), m, p);
    }

    private void cavern(BlockPos o, int floorY, int r, Palette m) {
        // Original excavation rather than copying a real-world/copyrighted structure.
        fill(new BlockPos(o.getX() - r, floorY - 8, o.getZ() - r),
                new BlockPos(o.getX() + r, floorY + 10, o.getZ() + r), state("air"));
        ring(o, floorY, r, 2, m.stone);
        for (int i = 0; i < Math.max(8, r / 4); i++) {
            double a = i * 2.3999632297;
            int rr = 4 + Math.floorMod(i * 17, Math.max(5, r - 4));
            light(new BlockPos(o.getX() + (int)(Math.cos(a) * rr), floorY + 1,
                    o.getZ() + (int)(Math.sin(a) * rr)), m);
        }
    }

    private void undergroundEntrances(BlockPos o, int y, int r, Palette m) {
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 2 * i / 4;
            BlockPos b = o.add((int)(Math.cos(a) * r / 2), 0, (int)(Math.sin(a) * r / 2));
            fill(b.add(-2, -8, -2), b.add(2, 0, 2), m.stone);
            fill(b.add(-1, -7, -3), b.add(1, 0, -2), state("air"));
        }
    }

    private void portalLandmark(BlockPos b, Palette m) {
        // Construct a legal obsidian frame and ignite it after the frame blocks are queued. Vanilla
        // neighbor updates can then form a real portal; directly placing portal blocks was unreliable.
        int w = 4, h = 8;
        for (int x=-w;x<=w;x++) { place.accept(b.add(x,0,0),m.obsidian); place.accept(b.add(x,h,0),m.obsidian); }
        for (int y=1;y<h;y++) { place.accept(b.add(-w,y,0),m.obsidian); place.accept(b.add(w,y,0),m.obsidian); }
        for (int x=-w+1;x<w;x++) for(int y=1;y<h;y++) place.accept(b.add(x,y,0),state("air"));
        place.accept(b.add(0,1,0),state("fire"));
    }

    private void lighting(BlockPos o, int y, int r, Palette m, BuildProfile p) {
        int step = Math.max(6, r / 10);
        for (int x = -r + 4; x <= r - 4; x += step) {
            terrainLight(o, x, -r + 4, y, m);
            terrainLight(o, x, r - 4, y, m);
        }
        for (int z = -r + 4; z <= r - 4; z += step) {
            terrainLight(o, -r + 4, z, y, m);
            terrainLight(o, r - 4, z, y, m);
        }
        if (p.roads()) for (int x = -r + 8; x <= r - 8; x += step * 2) terrainLight(o, x, 0, y, m);
    }

    private void terrainLight(BlockPos origin, int dx, int dz, int fallbackY, Palette m) {
        int x = origin.getX() + dx, z = origin.getZ() + dz;
        light(new BlockPos(x, surfaceY(x, z, fallbackY) + 1, z), m);
    }

    private void placeIfAir(BlockPos b, BlockState state) { air.accept(b, state); }
    private void light(BlockPos b, Palette m) { placeIfAir(b, m.lantern); }

    private void landscaping(BlockPos o, int y, int r, Palette m, BuildProfile p) {
        if (!p.landscaping()) return;
        int count = Math.min(250, Math.max(20, r));
        for (int i = 0; i < count; i++) {
            double a = i * 2.3999632297;
            int rr = 8 + Math.floorMod(i * 29, Math.max(10, r - 8));
            int dx = (int)(Math.cos(a) * rr), dz = (int)(Math.sin(a) * rr);
            int x = o.getX() + dx, z = o.getZ() + dz;
            BlockPos b = new BlockPos(x, surfaceY(x, z, y), z);
            placeIfAir(b, m.flower);
            if (i % 7 == 0) placeIfAir(b.add(1, 0, 0), m.leaves);
        }
    }

    private void plaza(BlockPos b, int r, Palette m) {
        disc(b, b.getY(), r, m.floor, m.trim);
        place.accept(b, m.water);
        ring(b, b.getY() + 1, Math.max(2, r / 2), 1, m.trim);
    }

    private void tower(BlockPos b, int r, int h, Palette m) {
        r = Math.max(r, 3);
        h = Math.max(h, 10);
        fill(b.add(-r, -1, -r), b.add(r, -1, r), m.stone);
        shell(b, r, r, h, m.wall);
        fill(b.add(-r + 1, 1, -r + 1), b.add(r - 1, h - 1, r - 1), state("air"));
        // Battlements
        for (int x = -r; x <= r; x++) {
            place.accept(b.add(x, h + 1, -r), (x + r) % 2 == 0 ? m.wall : m.trim);
            place.accept(b.add(x, h + 1, r), (x + r) % 2 == 0 ? m.wall : m.trim);
        }
        for (int z = -r; z <= r; z++) {
            place.accept(b.add(-r, h + 1, z), (z + r) % 2 == 0 ? m.wall : m.trim);
            place.accept(b.add(r, h + 1, z), (z + r) % 2 == 0 ? m.wall : m.trim);
        }
        // Arrow slits / windows up the shaft
        for (int yy = 3; yy < h - 1; yy += 3) {
            window(b.add(0, yy, -r), m.glass);
            window(b.add(0, yy, r), m.glass);
            window(b.add(-r, yy, 0), m.glass);
            window(b.add(r, yy, 0), m.glass);
        }
        fill(b.add(-r + 1, h, -r + 1), b.add(r - 1, h, r - 1), m.floor);
        placeIfAir(b.add(0, h + 2, 0), m.banner);
        door(b.add(0, 1, -r), m.door);
    }

    private void chimney(BlockPos b, int h, Palette m) { fill(b, b.add(0, h, 0), m.chimney); }

    private void door(BlockPos lower, BlockState state) {
        if (!state.contains(Properties.DOUBLE_BLOCK_HALF)) {
            place.accept(lower, state);
            return;
        }
        place.accept(lower, state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        place.accept(lower.up(), state.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    private void window(BlockPos b, BlockState s) { placeIfAir(b, s); }
    private void shell(BlockPos b, int w, int d, int h, BlockState s) { box(b.add(-w, 0, -d), b.add(w, h, d), s, false); }
    private void line(BlockPos a, BlockPos b, BlockState s) { box(a, b, s, true); }
    private void fill(BlockPos a, BlockPos b, BlockState s) { box(a, b, s, true); }

    private void disc(BlockPos c, int y, int radius, BlockState surface, BlockState edge) {
        int r2 = radius * radius;
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            int d = x*x + z*z;
            if (d <= r2) place.accept(c.add(x, y - c.getY(), z), d >= (radius - 2) * (radius - 2) ? edge : surface);
        }
    }

    private void ring(BlockPos c, int y, int radius, int thickness, BlockState s) {
        int outer = radius * radius;
        int inner = Math.max(0, radius - thickness) * Math.max(0, radius - thickness);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            int d = x*x + z*z;
            if (d <= outer && d >= inner) place.accept(c.add(x, y - c.getY(), z), s);
        }
    }

    private void road(BlockPos c, int y, int radius, BlockState s, boolean ns) { road(c, y, radius, s, ns, 0); }
    private void road(BlockPos c, int y, int radius, BlockState s, boolean ns, int offset) {
        if (ns) for (int z = -2; z <= 2; z++) for (int x = -radius; x <= radius; x++) place.accept(c.add(x, y-c.getY(), z+offset), s);
        else for (int x = -2; x <= 2; x++) for (int z = -radius; z <= radius; z++) place.accept(c.add(x+offset, y-c.getY(), z), s);
    }

    private void box(BlockPos a, BlockPos b, BlockState s, boolean solid) {
        int minX=Math.min(a.getX(),b.getX()), maxX=Math.max(a.getX(),b.getX());
        int minY=Math.min(a.getY(),b.getY()), maxY=Math.max(a.getY(),b.getY());
        int minZ=Math.min(a.getZ(),b.getZ()), maxZ=Math.max(a.getZ(),b.getZ());
        for(int x=minX;x<=maxX;x++) for(int y=minY;y<=maxY;y++) for(int z=minZ;z<=maxZ;z++) {
            if(!solid && x>minX&&x<maxX&&y>minY&&y<maxY&&z>minZ&&z<maxZ) continue;
            place.accept(new BlockPos(x,y,z),s);
        }
    }

    private static BlockState state(String id) { return Registries.BLOCK.get(Identifier.of("minecraft", id)).getDefaultState(); }

    private record Palette(BlockState ground, BlockState edge, BlockState road, BlockState wall, BlockState wood,
                           BlockState roof, BlockState glass, BlockState trim, BlockState door, BlockState fence,
                           BlockState lantern, BlockState flower, BlockState leaves, BlockState floor, BlockState water,
                           BlockState slab, BlockState barrel, BlockState chimney, BlockState banner, BlockState stone,
                           BlockState obsidian, BlockState portal, BlockState sail, BlockState planter) {
        Palette withBanner(BlockState replacement) {
            return new Palette(ground, edge, road, wall, wood, roof, glass, trim, door, fence, lantern,
                    flower, leaves, floor, water, slab, barrel, chimney, replacement, stone, obsidian, portal, sail, planter);
        }
        static Palette flammable(String style) {
            boolean jungle = style.toLowerCase(Locale.ROOT).contains("jungle") || style.toLowerCase(Locale.ROOT).contains("mayan") || style.toLowerCase(Locale.ROOT).contains("aztec");
            BlockState log = state(jungle ? "jungle_log" : "oak_log");
            BlockState planks = state(jungle ? "jungle_planks" : "oak_planks");
            BlockState leaves = state(jungle ? "jungle_leaves" : "oak_leaves");
            BlockState fence = state(jungle ? "jungle_fence" : "oak_fence");
            BlockState door = state(jungle ? "jungle_door" : "oak_door");
            BlockState slab = state(jungle ? "jungle_slab" : "oak_slab");
            BlockState banner = state(jungle ? "lime_banner" : "white_banner");
            BlockState flower = state(jungle ? "fern" : "poppy");
            BlockState candle = state(jungle ? "lime_candle" : "white_candle");
            BlockState barrel = state("barrel");
            BlockState wool = state(jungle ? "lime_wool" : "white_wool");
            // Every construction material here is a vanilla combustible block. Water is a fluid
            // utility, not a construction material; functional portals are rejected by validation
            // because a real Nether portal requires non-flammable obsidian.
            return new Palette(planks, log, planks, log, planks, leaves, leaves, fence, door, fence,
                    candle, flower, leaves, planks, state("water"), slab, barrel, log, banner, log,
                    log, state("nether_portal"), wool, fence);
        }

        static Palette from(String style) {
            String s = style.toLowerCase(Locale.ROOT);
            if (s.contains("jungle") || s.contains("mayan") || s.contains("aztec")) return new Palette(
                    state("grass_block"), state("jungle_log"), state("jungle_planks"), state("jungle_log"), state("jungle_planks"),
                    state("jungle_leaves"), state("lime_stained_glass"), state("jungle_fence"), state("jungle_door"), state("jungle_fence"),
                    state("soul_lantern"), state("fern"), state("jungle_leaves"), state("jungle_planks"), state("water"),
                    state("jungle_slab"), state("barrel"), state("jungle_log"), state("lime_banner"), state("jungle_log"),
                    state("obsidian"), state("nether_portal"), state("lime_wool"), state("jungle_fence"));
            if (s.contains("nordic") || s.contains("viking") || s.contains("scandinav")) return new Palette(
                    state("grass_block"), state("stone"), state("cobblestone"), state("stone_bricks"), state("spruce_planks"),
                    state("spruce_stairs"), state("light_blue_stained_glass"), state("spruce_log"), state("spruce_door"), state("spruce_fence"),
                    state("lantern"), state("blue_orchid"), state("spruce_leaves"), state("spruce_planks"), state("water"),
                    state("spruce_slab"), state("barrel"), state("stone_bricks"), state("blue_banner"), state("stone"),
                    state("obsidian"), state("nether_portal"), state("white_wool"), state("spruce_fence"));
            if (s.contains("gothic") || s.contains("dark")) return new Palette(
                    state("grass_block"), state("deepslate"), state("deepslate_bricks"), state("deepslate_bricks"), state("spruce_planks"),
                    state("deepslate_tiles"), state("purple_stained_glass"), state("blackstone_wall"), state("spruce_door"), state("spruce_fence"),
                    state("soul_lantern"), state("allium"), state("dark_oak_leaves"), state("deepslate_tiles"), state("water"),
                    state("deepslate_tile_slab"), state("barrel"), state("deepslate_bricks"), state("purple_banner"), state("deepslate"),
                    state("obsidian"), state("nether_portal"), state("purple_wool"), state("blackstone_wall"));
            if (s.contains("coastal light")) return new Palette(
                    state("grass_block"), state("calcite"), state("stone_bricks"), state("white_concrete"), state("oak_planks"),
                    state("light_blue_concrete"), state("light_blue_stained_glass"), state("light_gray_concrete"), state("oak_door"), state("spruce_fence"),
                    state("lantern"), state("cornflower"), state("oak_leaves"), state("smooth_quartz"), state("water"),
                    state("smooth_quartz_slab"), state("barrel"), state("white_concrete"), state("blue_banner"), state("stone_bricks"),
                    state("obsidian"), state("nether_portal"), state("white_wool"), state("spruce_fence"));
            if (s.contains("desert") || s.contains("arab") || s.contains("middle eastern")) return new Palette(
                    state("sandstone"), state("sandstone"), state("sandstone"), state("smooth_sandstone"), state("acacia_planks"),
                    state("smooth_sandstone"), state("cyan_stained_glass"), state("cut_sandstone"), state("acacia_door"), state("acacia_fence"),
                    state("lantern"), state("dead_bush"), state("acacia_leaves"), state("smooth_sandstone"), state("water"),
                    state("smooth_sandstone_slab"), state("barrel"), state("sandstone"), state("cyan_banner"), state("sandstone"),
                    state("obsidian"), state("nether_portal"), state("white_wool"), state("sandstone_wall"));
            return new Palette(
                    state("grass_block"), state("stone"), state("stone_bricks"), state("stone_bricks"), state("oak_planks"),
                    state("deepslate_tiles"), state("glass"), state("stone_brick_wall"), state("oak_door"), state("oak_fence"),
                    state("lantern"), state("poppy"), state("oak_leaves"), state("stone_bricks"), state("water"),
                    state("stone_slab"), state("barrel"), state("bricks"), state("white_banner"), state("stone"),
                    state("obsidian"), state("nether_portal"), state("white_wool"), state("stone_brick_wall"));
        }
    }
}
