package com.bluetruefire.aibuilder;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.block.BannerBlock;
import net.minecraft.block.entity.BannerBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BannerPatternsComponent;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.BlockStateArgument;
import net.minecraft.command.argument.BlockStateArgumentType;
import net.minecraft.item.BannerItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.WorldSavePath;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.Heightmap;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;


import java.io.IOException;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bluezeller's Advanced Building Technology (BABT) 1.0 engine.
 * Natural-language descriptions are interpreted into a universal BuildProfile and then
 * executed through a sectorized, resumable, vanilla-only construction queue.
 */
public class AIWorldBuilder implements ModInitializer {
    public static final String MOD_ID = "bluezeller_abt";
    private static final BuilderEngine ENGINE = new BuilderEngine();

    @Override public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
            CommandManager.literal("aibuilder")
                .then(CommandManager.literal("help").executes(c -> ENGINE.help(c.getSource())))
                .then(CommandManager.literal("plan").then(CommandManager.argument("description", StringArgumentType.greedyString()).executes(c -> ENGINE.createPlan(c.getSource(), StringArgumentType.getString(c,"description")))))
                .then(CommandManager.literal("ai").then(CommandManager.argument("description", StringArgumentType.greedyString()).executes(c -> ENGINE.createAIPlan(c.getSource(), StringArgumentType.getString(c,"description")))))
                .then(CommandManager.literal("ai_status").executes(c -> ENGINE.aiStatus(c.getSource())))
                .then(CommandManager.literal("edit").then(CommandManager.argument("description", StringArgumentType.greedyString()).executes(c -> ENGINE.editPlan(c.getSource(), StringArgumentType.getString(c,"description")))))
                .then(CommandManager.literal("undo").executes(c -> ENGINE.undoPlan(c.getSource())))
                .then(CommandManager.literal("name").then(CommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> ENGINE.name(c.getSource(), StringArgumentType.getString(c,"name")))))
                .then(CommandManager.literal("banner").executes(c -> ENGINE.captureBanner(c.getSource())))
                .then(CommandManager.literal("palette").executes(c -> ENGINE.capturePalette(c.getSource())))
                .then(CommandManager.literal("palette_clear").executes(c -> ENGINE.clearPalette(c.getSource())))
                .then(CommandManager.literal("preview").executes(c -> ENGINE.preview(c.getSource())))
                .then(CommandManager.literal("validate").executes(c -> ENGINE.validate(c.getSource())))
                .then(CommandManager.literal("confirm").executes(c -> ENGINE.confirm(c.getSource())))
                .then(CommandManager.literal("pause").executes(c -> ENGINE.pause(c.getSource())))
                .then(CommandManager.literal("resume").executes(c -> ENGINE.resume(c.getSource())))
                .then(CommandManager.literal("cancel").executes(c -> ENGINE.cancel(c.getSource())))
                .then(CommandManager.literal("status").executes(c -> ENGINE.status(c.getSource())))
                .then(CommandManager.literal("speed").then(CommandManager.argument("blocksPerTick", IntegerArgumentType.integer(1,20000)).executes(c -> ENGINE.speed(c.getSource(), IntegerArgumentType.getInteger(c,"blocksPerTick")))))
                .then(CommandManager.literal("fill").then(CommandManager.argument("from", BlockPosArgumentType.blockPos()).then(CommandManager.argument("to", BlockPosArgumentType.blockPos()).then(CommandManager.argument("block", BlockStateArgumentType.blockState(registryAccess)).executes(c -> {
                    BlockPos a=BlockPosArgumentType.getBlockPos(c,"from"), b=BlockPosArgumentType.getBlockPos(c,"to");
                    BlockStateArgument st=BlockStateArgumentType.getBlockState(c,"block");
                    return ENGINE.queueFill(c.getSource(),a,b,st.getBlockState());
                })))))
        ));
        ServerTickEvents.END_SERVER_TICK.register(ENGINE::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(ENGINE::save);
    }

    static final class BuilderEngine {
        private static final long MAX_PLAN_BLOCKS=6_000_000L;
        private static final int SECTOR_SHIFT=7; // 128x128 block sectors
        private static final int SAVE_INTERVAL=100;
        private final Map<Long,Deque<Placement>> sectors=new LinkedHashMap<>();
        private final Map<BlockPos,Placement> planned=new LinkedHashMap<>();
        private final List<String> revisions=new ArrayList<>();
        private final Map<String,Integer> palette=new LinkedHashMap<>();
        private final Map<Long,Integer> heightCache=new HashMap<>();
        private final List<BlockPos> portalIgnitions=new ArrayList<>();
        private int portalVerificationFailures;
        private String recoveryWarning = "";
        private final Map<String,Integer> reserved=new HashMap<>();
        private AIPlannerClient ai;
        private String prompt="", previousPrompt="", civilizationName="", bannerItem="", bannerData="", worldKey="minecraft:overworld";
        private BannerPatternsComponent bannerPatterns = BannerPatternsComponent.DEFAULT;
        private int harborFacing = -1;
        private int harborDistance = -1;
        private BuildProfile profile;
        private BlockPos origin=BlockPos.ORIGIN;
        private int bottomY=-64, topY=320;
        private long total,done,lastSaveTick,lastTickPlacements,rejectedByRules,limitRejected,lastTickNanos;
        private ServerWorld buildWorld;
        private int speed=500;
        private boolean adaptive=true,paused=true,hasPlan=false,loaded=false;
        private long currentSector=Long.MIN_VALUE;
        /** Ticks remaining to show footprint/sample particles while the plan is paused. */
        private int previewTicksLeft=0;
        /** True when origin was auto-selected rather than the player's exact feet. */
        private boolean autoSited=false;
        private final java.util.List<java.util.UUID> previewEntityIds=new java.util.ArrayList<>();

        int aiStatus(ServerCommandSource s){
            try { if(ai==null) ai=AIPlannerClient.from(s.getServer().getSavePath(WorldSavePath.ROOT).resolve("babt")); } catch(IOException e) { return error(s,"Could not read AI provider configuration."); }
            s.sendFeedback(()->Text.literal(ai.isLocal()?"§aAI planner: local Ollama at "+ai.endpoint()+" (model "+ai.model()+"); no API key required":"§eAI planner: remote "+ai.provider()+" (model "+ai.model()+")"+(ai.configured()?" configured":" - set api_key in BABT config")),false);
            return 1;
        }

        int createAIPlan(ServerCommandSource s,String text){
            if(text.isBlank()) return error(s,"Description cannot be empty.");
            if(hasPlan&&!paused) return error(s,"A build is running. Pause or cancel it first.");
            try { if(ai==null) ai=AIPlannerClient.from(s.getServer().getSavePath(WorldSavePath.ROOT).resolve("babt")); } catch(IOException e) { return error(s,"Could not read AI provider configuration."); }
            if(!ai.configured()) return error(s,"Remote AI is selected but no API key is configured. For free local AI, set provider=ollama in babt/ai-provider.properties.");
            ServerCommandSource source=s; MinecraftServer server=s.getServer();
            source.sendFeedback(()->Text.literal("§bBABT: §fSending the description to the configured AI planner..."),false);
            ai.interpret(text.trim()).whenComplete((result,err)->server.execute(()->{
                if(err!=null){ source.sendError(Text.literal("AI planner failed: "+(err.getCause()!=null?err.getCause().getMessage():err.getMessage()))); return; }
                prompt=text.trim(); previousPrompt=""; revisions.clear(); revisions.add(prompt); civilizationName="";bannerItem="";bannerData="";bannerPatterns=BannerPatternsComponent.DEFAULT;
                queueClear(); buildWorld=source.getWorld(); worldKey=buildWorld.getRegistryKey().getValue().toString(); bottomY=buildWorld.getBottomY(); topY=buildWorld.getTopYInclusive(); profile=result;
                origin=findBestBuildOrigin(source, profile, text); autoSited=true; hasPlan=true; paused=true; done=0; total=0;
                ArchitecturePlanner planner=newPlanner();
                String preflight=preflightBudgetIssue();
                if(preflight!=null){queueClear();hasPlan=false;save(server);source.sendError(Text.literal(preflight));return;}
                planner.build(origin,profile,prompt); total=planned.size();
                if(total>MAX_PLAN_BLOCKS){queueClear();hasPlan=false;save(server);source.sendError(Text.literal("AI plan exceeds the 6,000,000-placement memory safety limit."));return;}
                String issue=validateRules(); if(issue!=null){queueClear();hasPlan=false;save(server);source.sendError(Text.literal("AI plan rejected: "+issue));return;}
                try { savePlanSnapshot(server); } catch(IOException ex) { queueClear(); hasPlan=false; save(server); source.sendError(Text.literal("Could not persist the construction plan safely: "+ex.getMessage())); return; }
                save(server); source.sendFeedback(()->Text.literal("§aAI plan created with §f"+ai.model()+"§a. Radius: §f"+profile.radius()+"§a, planned blocks: §f"+total),false);
                source.sendFeedback(()->Text.literal("§eReview with /aibuilder preview, validate, then /aibuilder name <name> and /aibuilder confirm."),false);
            }));
            return 1;
        }

        int help(ServerCommandSource s){
            s.sendFeedback(()->Text.literal("§bBluezeller's Advanced Building Technology (BABT) 0.9.10-dev"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder plan <description> §7local deterministic planner"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder ai <description> §7use local Ollama (default) or configured remote AI"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder ai_status §7show AI provider status"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder edit <description> §7replace the plan; /aibuilder undo restores the prior revision"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder name <name> §7required before confirmation"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder banner §7capture held banner color and pattern layers"),false);
            s.sendFeedback(()->Text.literal("§f/aibuilder palette | palette_clear | preview (ghost blocks) | validate | confirm | pause | resume | cancel | status | speed <blocks/tick>"),false);
            return 1;
        }

        int createPlan(ServerCommandSource s,String text){
            if(text.isBlank())return error(s,"Description cannot be empty.");
            if(hasPlan&&!paused)return error(s,"A build is running. Pause or cancel it first.");
            prompt=text.trim(); previousPrompt=""; revisions.clear(); revisions.add(prompt); civilizationName="";bannerItem="";bannerData="";bannerPatterns=BannerPatternsComponent.DEFAULT;
            return rebuild(s,true);
        }
        int editPlan(ServerCommandSource s,String text){
            if(!hasPlan)return error(s,"No plan exists.");
            if(!paused)return error(s,"Pause the build before editing.");
            if(text.isBlank())return error(s,"Description cannot be empty.");
            previousPrompt=prompt; revisions.add(text.trim()); prompt=text.trim(); civilizationName="";
            return rebuild(s,false);
        }
        int undoPlan(ServerCommandSource s){
            if(!hasPlan||revisions.size()<2)return error(s,"No previous plan revision is available.");
            if(!paused)return error(s,"Pause the build before undoing the plan.");
            revisions.remove(revisions.size()-1); prompt=revisions.get(revisions.size()-1); civilizationName="";
            return rebuild(s,false);
        }
        private int rebuild(ServerCommandSource s,boolean first){
            queueClear(); clearPreviewEntities(); ServerWorld w=s.getWorld(); buildWorld=w; worldKey=w.getRegistryKey().getValue().toString(); bottomY=w.getBottomY(); topY=w.getTopYInclusive(); profile=BuildProfile.interpret(prompt);
            origin=findBestBuildOrigin(s, profile, prompt); autoSited=!origin.equals(blockPosition(s));
            hasPlan=true; paused=true; done=0; total=0; bannerItem=first?"":bannerItem; previewTicksLeft=0;
            ArchitecturePlanner planner=newPlanner();
            String preflight=preflightBudgetIssue();
            if(preflight!=null){queueClear();hasPlan=false;save(s.getServer());return error(s,preflight);}
            planner.build(origin,profile,prompt);
            total=planned.size();
            if(total>MAX_PLAN_BLOCKS){queueClear();hasPlan=false;save(s.getServer());return error(s,"The plan exceeds the 6,000,000-placement memory safety limit.");}
            String issue=validateRules();
            if(issue!=null){queueClear();hasPlan=false;save(s.getServer());return error(s,issue);}
            try { savePlanSnapshot(s.getServer()); } catch(IOException ex) { queueClear(); hasPlan=false; save(s.getServer()); return error(s,"Could not persist the construction plan safely: "+ex.getMessage()); }
            save(s.getServer());
            s.sendFeedback(()->Text.literal("§aUniversal plan created: §f"+profile.style()+"§a, radius §f"+profile.radius()+"§a, planned blocks §f"+total+"§a at §f"+origin.getX()+" "+origin.getY()+" "+origin.getZ()+(autoSited?" §7(auto site)":"")),false);
            s.sendFeedback(()->Text.literal("§eNo real blocks placed yet. Run §f/aibuilder preview§e to see ghost blocks, §fvalidate§e, then §fconfirm§e."),false);
            return 1;
        }

        private int rebuildAtExistingOrigin(ServerCommandSource s) {
            if(!hasPlan || profile==null) return error(s,"Create a plan first.");
            if(!paused) return error(s,"Pause the build before changing its banner or inventory palette.");
            queueClear();
            if(buildWorld==null) { buildWorld=s.getWorld(); worldKey=buildWorld.getRegistryKey().getValue().toString(); }
            bottomY=buildWorld.getBottomY(); topY=buildWorld.getTopYInclusive(); hasPlan=true; paused=true; done=0; total=0;
            ArchitecturePlanner planner=newPlanner();
            String preflight=preflightBudgetIssue();
            if(preflight!=null){queueClear();hasPlan=false;save(s.getServer());return error(s,preflight);}
            planner.build(origin,profile,prompt); total=planned.size();
            if(total>MAX_PLAN_BLOCKS) { queueClear(); hasPlan=false; save(s.getServer()); return error(s,"The revised plan exceeds the 6,000,000-placement safety limit."); }
            String issue=validateRules();
            if(issue!=null) { queueClear(); hasPlan=false; save(s.getServer()); return error(s,issue); }
            try { savePlanSnapshot(s.getServer()); } catch(IOException ex) { queueClear(); hasPlan=false; save(s.getServer()); return error(s,"Could not persist the revised plan: "+ex.getMessage()); }
            save(s.getServer());
            s.sendFeedback(()->Text.literal("§aPlan regenerated at its original coordinates. Review with /aibuilder preview and /aibuilder validate before confirming."),false);
            return 1;
        }

        int name(ServerCommandSource s,String n){if(!hasPlan)return error(s,"Create a plan first."); n=n.trim();if(n.isBlank()||n.length()>64)return error(s,"Name must be 1-64 characters.");civilizationName=n;save(s.getServer());return 1;}
        int captureBanner(ServerCommandSource s){
            if(!hasPlan)return error(s,"Create a plan first.");
            if(!paused)return error(s,"Pause the build before changing its banner.");
            ServerPlayerEntity p;try{p=s.getPlayerOrThrow();}catch(Exception e){return error(s,"Only a player can capture a banner.");}
            ItemStack st=p.getMainHandStack();if(st.isEmpty()||!(st.getItem() instanceof BannerItem))return error(s,"Hold a banner in your main hand.");
            bannerItem=Registries.ITEM.getId(st.getItem()).toString();
            BannerPatternsComponent patterns=st.get(DataComponentTypes.BANNER_PATTERNS);
            bannerPatterns=patterns==null?BannerPatternsComponent.DEFAULT:patterns;
            String json=BannerPatternsComponent.CODEC.encodeStart(RegistryOps.of(JsonOps.INSTANCE,s.getServer().getRegistryManager()),bannerPatterns).getOrThrow().toString();
            bannerData=java.util.Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
            s.sendFeedback(()->Text.literal("§aBanner base color and "+bannerPatterns.layers().size()+" pattern layer(s) saved."),false);return rebuildAtExistingOrigin(s);
        }
        int capturePalette(ServerCommandSource s){
            if(!hasPlan)return error(s,"Create a plan first.");
            if(!paused)return error(s,"Pause the build before changing its inventory palette.");
            ServerPlayerEntity p;try{p=s.getPlayerOrThrow();}catch(Exception e){return error(s,"Only a player can capture an inventory palette.");}
            Map<String,Integer> captured=new LinkedHashMap<>();
            for(int i=0;i<p.getInventory().size();i++){ItemStack st=p.getInventory().getStack(i);if(st.isEmpty()||!(st.getItem() instanceof BlockItem bi))continue;Identifier id=Registries.BLOCK.getId(bi.getBlock());if("minecraft".equals(id.getNamespace()))captured.merge(id.toString(),st.getCount(),Integer::sum);}
            if(captured.isEmpty())return error(s,"No vanilla block items were found in your inventory; the existing palette was left unchanged.");
            palette.clear();palette.putAll(captured);reserved.clear();
            // Rebuild at the original plan coordinates so capturing inventory does not move the build site.
            return rebuildAtExistingOrigin(s);
        }
        int clearPalette(ServerCommandSource s){
            if(hasPlan && !paused)return error(s,"Pause the build before changing its inventory palette.");
            palette.clear();reserved.clear();
            if(hasPlan && !prompt.isBlank()) return rebuildAtExistingOrigin(s);
            save(s.getServer());s.sendFeedback(()->Text.literal("§aInventory palette disabled."),false);return 1;
        }

        int preview(ServerCommandSource s){
            if(!hasPlan)return error(s,"No active plan.");
            if(buildWorld==null) buildWorld=s.getWorld();
            s.sendFeedback(()->Text.literal("§bPreview §7| name="+(civilizationName.isBlank()?"<required>":civilizationName)+" | style="+profile.style()+" | radius="+profile.radius()+" | blocks="+total+(autoSited?" | §asite auto-selected":"")),false);
            s.sendFeedback(()->Text.literal("§7Origin §f"+origin.getX()+" "+origin.getY()+" "+origin.getZ()+" §7| features: roads="+profile.roads()+", commerce="+profile.commercial()+", fortress="+profile.fortified()+", harbor="+profile.harbor()+", underground="+profile.underground()+", portal="+profile.portal()),false);
            if(RegionalLayoutPlanner.isRegionalRequest(prompt)) {
                RegionalLayoutPlanner.Layout layout=RegionalLayoutPlanner.solve(prompt,harborFacing,profile.radius(),harborDistance);
                for(RegionalLayoutPlanner.Site site:layout.sites()) s.sendFeedback(()->Text.literal("§bRegion §7| "+site.role()+" offset=("+site.dx()+","+site.dz()+") radius="+site.radius()),false);
                s.sendFeedback(()->Text.literal("§7Regional constraints: river="+layout.needsRiver()+", artificial ocean="+layout.needsArtificialOcean()+", layered capital="+layout.layeredCapital()+", prison tunnel="+(layout.hasHollow()&&layout.hasPrison())),false);
            }
            int shown=spawnPreviewGhosts(buildWorld);
            previewTicksLeft=20*30; // keep ghosts + particles for 30s; refresh extends
            s.sendFeedback(()->Text.literal("§aShowing ghost preview of §f"+shown+"§a sample blocks at the build site for 30s. Walk over and look. Run §f/aibuilder confirm§a to build for real."),false);
            return 1;
        }
        int validate(ServerCommandSource s){if(!hasPlan)return error(s,"No active plan.");String issue=validateRules();if(issue!=null)return error(s,issue);s.sendFeedback(()->Text.literal("§aValidation passed: vanilla blocks, footprint, world height, palette rules and safety limits are valid."),false);return 1;}
        int confirm(ServerCommandSource s){if(!hasPlan)return error(s,"No active plan.");clearPreviewEntities();previewTicksLeft=0;if(civilizationName.isBlank())return error(s,"You must set /aibuilder name <name> before confirmation.");String issue=validateRules();if(issue!=null)return error(s,issue);paused=false;save(s.getServer());s.sendFeedback(()->Text.literal("§aConstruction confirmed for §f"+civilizationName+"§a."),false);return 1;}
        int pause(ServerCommandSource s){if(!hasPlan)return error(s,"No active plan.");paused=true;save(s.getServer());return 1;}
        int resume(ServerCommandSource s){if(!hasPlan)return error(s,"No active plan.");paused=false;save(s.getServer());return 1;}
        int cancel(ServerCommandSource s){clearPreviewEntities();queueClear();hasPlan=false;paused=true;done=total=0;previewTicksLeft=0;save(s.getServer());s.sendFeedback(()->Text.literal("§cPlan cancelled. Existing world blocks are intentionally not rolled back."),false);return 1;}
        int speed(ServerCommandSource s,int v){speed=v;adaptive=true;save(s.getServer());s.sendFeedback(()->Text.literal("§aPlacement ceiling set to "+v+" blocks/tick; adaptive throttling remains enabled."),false);return 1;}
        int status(ServerCommandSource s){s.sendFeedback(()->Text.literal("§bBABT §7| "+(hasPlan?(civilizationName.isBlank()?"<unnamed>":civilizationName):"idle")+" | "+done+"/"+total+" | "+(paused?"paused":"building")+" | sectors="+sectors.size()+" | ceiling="+speed+(portalVerificationFailures>0?" | portal warnings="+portalVerificationFailures:"")+(recoveryWarning.isBlank()?"":" | recovery warning: "+recoveryWarning)),false);return 1;}

        int queueFill(ServerCommandSource s,BlockPos a,BlockPos b,BlockState st){
            if(!isVanilla(st))return error(s,"Only vanilla blocks are permitted.");
            if(hasPlan&&!paused)return error(s,"Pause or cancel the active build before adding a manual fill.");
            long dx=Math.abs((long)a.getX()-b.getX())+1L, dy=Math.abs((long)a.getY()-b.getY())+1L, dz=Math.abs((long)a.getZ()-b.getZ())+1L;
            if(dx>MAX_PLAN_BLOCKS||dy>MAX_PLAN_BLOCKS||dz>MAX_PLAN_BLOCKS||dx*dy>MAX_PLAN_BLOCKS||dx*dy*dz>MAX_PLAN_BLOCKS)return error(s,"Fill exceeds the safety limit.");
            long centerX=((long)a.getX()+b.getX())/2L, centerZ=((long)a.getZ()+b.getZ())/2L;
            long horizontalRadius=Math.max(Math.max(Math.abs((long)a.getX()-centerX),Math.abs((long)b.getX()-centerX)),Math.max(Math.abs((long)a.getZ()-centerZ),Math.abs((long)b.getZ()-centerZ)));
            if(horizontalRadius>4096L)return error(s,"Fill exceeds the supported 8,193-block horizontal span.");
            if(hasPlan && buildWorld!=null && !buildWorld.getRegistryKey().equals(s.getWorld().getRegistryKey()))return error(s,"The active plan belongs to another dimension. Cancel it before creating a fill here.");
            if(!hasPlan) {
                buildWorld=s.getWorld(); worldKey=buildWorld.getRegistryKey().getValue().toString(); bottomY=buildWorld.getBottomY(); topY=buildWorld.getTopYInclusive();
                origin=new BlockPos((int)(((long)a.getX()+b.getX())/2),(int)(((long)a.getY()+b.getY())/2),(int)(((long)a.getZ()+b.getZ())/2));
                int radius=(int)Math.min(4096,Math.max(Math.max(Math.abs((long)a.getX()-origin.getX()),Math.abs((long)b.getX()-origin.getX())),Math.max(Math.abs((long)a.getZ()-origin.getZ()),Math.abs((long)b.getZ()-origin.getZ()))));
                profile = new BuildProfile(Math.max(18, radius), 4, "manual fill", false, false, false, false, false, false, false, false, false, false, false, false, false, false, false, 0);
                prompt="manual fill from "+a.getX()+","+a.getY()+","+a.getZ()+" to "+b.getX()+","+b.getY()+","+b.getZ(); civilizationName=""; revisions.clear(); revisions.add(prompt);
            }
            if(Math.min(a.getY(),b.getY())<bottomY || Math.max(a.getY(),b.getY())>=topY)return error(s,"Fill extends outside this dimension's build height.");
            for(long x=Math.min(a.getX(),b.getX());x<=(long)Math.max(a.getX(),b.getX());x++)
                for(long y=Math.min(a.getY(),b.getY());y<=(long)Math.max(a.getY(),b.getY());y++)
                    for(long z=Math.min(a.getZ(),b.getZ());z<=(long)Math.max(a.getZ(),b.getZ());z++)
                        placePlanned(new BlockPos((int)x,(int)y,(int)z),st);
            total=planned.size();paused=true;hasPlan=true;
            String issue=validateRules(); if(issue!=null)return error(s,issue);
            try { savePlanSnapshot(s.getServer()); } catch(IOException ex) { return error(s,"Could not persist the manual fill safely: "+ex.getMessage()); }
            save(s.getServer());s.sendFeedback(()->Text.literal("§aManual fill plan created with "+total+" placements. Name it, validate it, then confirm."),false);return 1;
        }

        private String preflightBudgetIssue() {
            if (profile == null || !RegionalLayoutPlanner.isUnderwaterRequest(prompt)) return null;
            boolean regional = RegionalLayoutPlanner.isRegionalRequest(prompt);
            boolean needsBasin;
            int radius;
            if (regional) {
                RegionalLayoutPlanner.Layout layout = RegionalLayoutPlanner.solve(prompt, harborFacing, profile.radius(), harborDistance);
                needsBasin = layout.needsArtificialOcean();
                radius = layout.sites().stream().filter(site -> site.role() == RegionalLayoutPlanner.Role.UNDERWATER_SETTLEMENT)
                        .mapToInt(RegionalLayoutPlanner.Site::radius).findFirst().orElse(profile.radius());
            } else {
                needsBasin = harborFacing < 0 || harborDistance < 0;
                radius = profile.radius();
            }
            if (!needsBasin) return null;
            int verticalBlocks = Math.max(1, (buildWorld == null ? 63 : buildWorld.getSeaLevel()) - ((buildWorld == null ? 63 : buildWorld.getSeaLevel()) - 30) + 1);
            long estimate = RegionalLayoutPlanner.estimatedArtificialOceanPlacements(radius, verticalBlocks);
            if (estimate > MAX_PLAN_BLOCKS - 1_500_000L) {
                return "An artificial ocean of radius " + radius + " would consume about " + estimate + " placements before buildings are added. Move the plan to a natural coast or reduce the underwater footprint; BABT will not start a plan likely to exceed its 6,000,000-placement safety limit.";
            }
            return null;
        }

        private ArchitecturePlanner newPlanner() {
            harborDistance = -1;
            harborFacing = profile != null && profile.harbor() ? findHarborFacing() : -1;
            if (harborFacing >= 0 && RegionalLayoutPlanner.isUnderwaterRequest(prompt)) {
                boolean regional=RegionalLayoutPlanner.isRegionalRequest(prompt);
                boolean siteHasWater=regional?waterAtRegionalUnderwaterSite(harborFacing):waterAtOrigin();
                if(!siteHasWater) {
                    harborDistance=-1;
                    if(!regional) harborFacing=-1;
                }
            }
            return new ArchitecturePlanner(this::placePlanned, this::placeIfAirPlanned,
                    (x, z) -> surfaceOrSeabed(x, z), customBannerState(), harborFacing, harborDistance, buildWorld==null?63:buildWorld.getSeaLevel());
        }


        private int surfaceOrSeabed(int x, int z) {
            if (buildWorld == null) return origin.getY();
            long key = ((long)x << 32) ^ (z & 0xffffffffL);
            Integer cached = heightCache.get(key);
            if (cached != null) return cached;
            int surface = buildWorld.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            int sea = buildWorld.getSeaLevel();
            if (buildWorld.getBlockState(new BlockPos(x, Math.max(buildWorld.getBottomY(), sea - 1), z)).getFluidState().isStill()) {
                for (int y = Math.min(sea - 1, buildWorld.getTopYInclusive() - 1); y >= buildWorld.getBottomY(); y--) {
                    BlockState state = buildWorld.getBlockState(new BlockPos(x, y, z));
                    if (!state.isAir() && state.getFluidState().isEmpty()) { surface = y + 1; break; }
                }
            }
            heightCache.put(key, surface);
            return surface;
        }


        /** Pick a flatter, safer nearby site instead of always building under the player's feet. */
        private BlockPos findBestBuildOrigin(ServerCommandSource s, BuildProfile p, String description) {
            ServerWorld w = s.getWorld();
            BlockPos feet = blockPosition(s);
            if (w == null || p == null) return feet;
            // Underwater / harbor plans stay near the player so coast detection remains meaningful.
            if (RegionalLayoutPlanner.isUnderwaterRequest(description) || p.harbor()) {
                int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, feet.getX(), feet.getZ());
                return new BlockPos(feet.getX(), y, feet.getZ());
            }
            int sampleR = Math.min(20, Math.max(6, p.radius() / 8));
            int searchR = Math.min(96, Math.max(24, p.radius()));
            int step = Math.max(4, sampleR / 2);
            BlockPos best = feet;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (int dx = -searchR; dx <= searchR; dx += step) {
                for (int dz = -searchR; dz <= searchR; dz += step) {
                    int x = feet.getX() + dx;
                    int z = feet.getZ() + dz;
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    double score = scoreBuildSite(w, x, y, z, sampleR);
                    // Prefer closer sites when scores are similar.
                    double dist = Math.sqrt((double) dx * dx + (double) dz * dz);
                    score -= dist * 0.02;
                    if (score > bestScore) {
                        bestScore = score;
                        best = new BlockPos(x, y, z);
                    }
                }
            }
            return best;
        }

        private double scoreBuildSite(ServerWorld w, int cx, int cy, int cz, int sampleR) {
            int samples = 0;
            double sum = 0, sumSq = 0;
            int water = 0, solid = 0;
            for (int dx = -sampleR; dx <= sampleR; dx += Math.max(1, sampleR / 3)) {
                for (int dz = -sampleR; dz <= sampleR; dz += Math.max(1, sampleR / 3)) {
                    int x = cx + dx, z = cz + dz;
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                    samples++;
                    sum += y;
                    sumSq += (double) y * y;
                    BlockPos ground = new BlockPos(x, Math.max(w.getBottomY(), y - 1), z);
                    var st = w.getBlockState(ground);
                    if (!st.getFluidState().isEmpty()) water++;
                    else if (!st.isAir()) solid++;
                }
            }
            if (samples < 3) return -1e9;
            double mean = sum / samples;
            double var = Math.max(0, sumSq / samples - mean * mean);
            double score = 100.0 - var * 4.0; // flatter is better
            score -= water * 8.0;
            score += Math.min(solid, samples) * 0.5;
            // Avoid building deep underwater surfaces for normal settlements.
            if (cy < w.getSeaLevel() - 2) score -= 25;
            return score;
        }

        private void clearPreviewEntities() {
            if (buildWorld == null || previewEntityIds.isEmpty()) {
                previewEntityIds.clear();
                return;
            }
            for (java.util.UUID id : previewEntityIds) {
                var e = buildWorld.getEntity(id);
                if (e != null) e.discard();
            }
            previewEntityIds.clear();
        }

        /**
         * Spawn Block Display entities as a Litematica-like ghost of the plan.
         * Caps entity count for performance; samples across the plan so the shape is still readable.
         */
        private int spawnPreviewGhosts(ServerWorld world) {
            clearPreviewEntities();
            if (world == null || planned.isEmpty()) return 0;
            final int CAP = 1200;
            int totalPlanned = planned.size();
            int stride = Math.max(1, totalPlanned / CAP);
            int shown = 0, index = 0;
            for (Placement p : planned.values()) {
                if ((index++ % stride) != 0) continue;
                if (p.state().isAir()) continue;
                try {
                    DisplayEntity.BlockDisplayEntity display = EntityType.BLOCK_DISPLAY.create(world, SpawnReason.COMMAND);
                    if (display == null) continue;
                    BlockPos pos = p.pos();
                    display.refreshPositionAndAngles(pos.getX(), pos.getY(), pos.getZ(), 0f, 0f);
                    display.setBlockState(p.state());
                    // Slight lift + glow makes the ghost readable against terrain.
                    display.setGlowing(true);
                    world.spawnEntity(display);
                    previewEntityIds.add(display.getUuid());
                    shown++;
                    if (shown >= CAP) break;
                } catch (RuntimeException ignored) {
                    // Mapping differences should not break planning.
                }
            }
            // Always mark footprint corners with end-rod particles on the next ticks.
            return shown;
        }

        private void pulsePreviewParticles(ServerWorld world) {
            if (origin == null || profile == null) return;
            int r = Math.min(profile.radius(), 64);
            int y = origin.getY() + 1;
            // Footprint rectangle corners + mid-edges
            int[][] pts = {
                {origin.getX() - r, origin.getZ() - r},
                {origin.getX() + r, origin.getZ() - r},
                {origin.getX() - r, origin.getZ() + r},
                {origin.getX() + r, origin.getZ() + r},
                {origin.getX(), origin.getZ() - r},
                {origin.getX(), origin.getZ() + r},
                {origin.getX() - r, origin.getZ()},
                {origin.getX() + r, origin.getZ()}
            };
            for (int[] pt : pts) {
                world.spawnParticles(ParticleTypes.END_ROD, pt[0] + 0.5, y, pt[1] + 0.5, 2, 0.15, 0.4, 0.15, 0.01);
            }
            world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, origin.getX() + 0.5, origin.getY() + 2, origin.getZ() + 0.5, 4, 0.3, 0.5, 0.3, 0.02);
        }

        // Look for still water near the requested site and orient docks toward the nearest cardinal approach.
        private int findHarborFacing() {
            if (buildWorld == null) return -1;
            int sea = buildWorld.getSeaLevel();
            int bestFacing = -1, bestDistance = Integer.MAX_VALUE;
            int maxDistance = Math.min(512, Math.max(64, profile.radius()));
            java.util.Set<Long> surveyedChunks = new java.util.HashSet<>();
            // Coarse 32-block survey first: bounded terrain reads, and each chunk is force-loaded
            // at most once. This avoids a 1,000+ position scan repeatedly requesting the same chunk.
            for (int facing = 0; facing < 4; facing++) {
                int firstWater = Integer.MAX_VALUE;
                for (int distance = 32; distance <= maxDistance && firstWater == Integer.MAX_VALUE; distance += 32) {
                    for (int lateral = -32; lateral <= 32; lateral += 32) {
                        int[] sample = cardinalPoint(facing, distance, lateral);
                        if (surveyedWater(sample[0], sample[1], sea, surveyedChunks)) { firstWater = distance; break; }
                    }
                }
                if (firstWater < bestDistance) { bestDistance = firstWater; bestFacing = facing; }
            }
            if (bestFacing < 0) { harborDistance=-1; return -1; }
            // Refine the selected coast distance to eight-block precision around the first hit.
            int refined = bestDistance;
            for (int distance=Math.max(16,bestDistance-32); distance<=Math.min(maxDistance,bestDistance+32); distance+=8) {
                for(int lateral=-24;lateral<=24;lateral+=8) {
                    int[] sample=cardinalPoint(bestFacing,distance,lateral);
                    if(surveyedWater(sample[0],sample[1],sea,surveyedChunks)) { refined=Math.min(refined,distance); break; }
                }
            }
            harborDistance=refined;
            return bestFacing;
        }

        private int[] cardinalPoint(int facing,int distance,int lateral) {
            int x=origin.getX(),z=origin.getZ();
            switch(facing) {
                case 0 -> { x+=distance; z+=lateral; }
                case 1 -> { x-=lateral; z+=distance; }
                case 2 -> { x-=distance; z-=lateral; }
                default -> { x+=lateral; z-=distance; }
            }
            return new int[]{x,z};
        }

        private boolean surveyedWater(int x,int z,int sea,java.util.Set<Long> surveyedChunks) {
            int cx=x>>4,cz=z>>4; long key=((long)cx<<32)^(cz&0xffffffffL);
            if(!buildWorld.isChunkLoaded(cx,cz)) {
                // Planning must not synchronously load hundreds of chunks in one command.
                // Permit a small, explicit survey budget; farther unloaded samples are treated
                // as unknown and the plan can fall back to an artificial basin where supported.
                if(!surveyedChunks.contains(key)) {
                    if(surveyedChunks.size()>=8) return false;
                    surveyedChunks.add(key);
                    buildWorld.getChunk(cx,cz);
                }
                if(!buildWorld.isChunkLoaded(cx,cz)) return false;
            }
            return buildWorld.getBlockState(new BlockPos(x,sea-1,z)).getFluidState().isStill();
        }

        private boolean waterAtOrigin() {
            if(buildWorld==null) return false;
            int x=origin.getX(),z=origin.getZ(),sea=buildWorld.getSeaLevel();
            if(!buildWorld.isChunkLoaded(x>>4,z>>4)) return false;
            return buildWorld.getBlockState(new BlockPos(x,sea-1,z)).getFluidState().isStill();
        }

        private boolean waterAtRegionalUnderwaterSite(int facing) {
            if(buildWorld==null) return false;
            int[] direction=RegionalLayoutPlanner.direction(facing);
            int distance=Math.max(525,harborDistance+275);
            int x=origin.getX()+direction[0]*distance, z=origin.getZ()+direction[1]*distance;
            int sea=buildWorld.getSeaLevel();
            int[][] offsets={{0,0},{160,0},{-160,0},{0,160},{0,-160},{113,113},{113,-113},{-113,113},{-113,-113}};
            java.util.Set<Long> surveyedChunks=new java.util.HashSet<>();
            for(int[] offset:offsets) {
                int sx=x+offset[0],sz=z+offset[1];
                if(!surveyedWater(sx,sz,sea,surveyedChunks)) return false;
            }
            return true;
        }

        private BlockState customBannerState() {
            if (bannerItem.isBlank()) return null;
            try {
                Item item=Registries.ITEM.get(Identifier.of(bannerItem));
                if (item instanceof BlockItem blockItem && blockItem.getBlock() instanceof BannerBlock) return blockItem.getBlock().getDefaultState();
            } catch (RuntimeException ignored) { }
            return null;
        }

        private void applyBannerPatterns(ServerWorld world, BlockPos pos) {
            if (bannerItem.isBlank()) return;
            // Apply even when pattern layers are empty so a plain colored banner still
            // gets consistent component data on the block entity.
            BlockEntity entity=world.getBlockEntity(pos);
            if (!(entity instanceof BannerBlockEntity)) return;
            try {
                Item item=Registries.ITEM.get(Identifier.of(bannerItem));
                if (!(item instanceof BannerItem)) return;
                ItemStack source=new ItemStack(item);
                source.set(DataComponentTypes.BANNER_PATTERNS,bannerPatterns);
                entity.setComponents(source.getComponents());
                entity.markDirty();
                BlockState state=world.getBlockState(pos);
                world.updateListeners(pos,state,state,Block.NOTIFY_ALL);
            } catch (RuntimeException ignored) { }
        }

        private void placePlanned(BlockPos pos,BlockState st){enqueue(pos,st,profile!=null&&profile.preserveExisting());}
        // The planner uses this callback both for non-destructive decorations and for carving
        // interiors/caverns with AIR. In normal mode these must overwrite terrain; only an
        // explicit preserve-existing request makes every placement non-destructive.
        private void placeIfAirPlanned(BlockPos pos,BlockState st){enqueue(pos,st,profile!=null&&profile.preserveExisting());}
        private void enqueue(BlockPos pos,BlockState st,boolean onlyAir){
            if(!planned.containsKey(pos) && planned.size()>=MAX_PLAN_BLOCKS){limitRejected++;return;}
            if(!isAllowed(st)||!insideHeight(pos)||!withinFootprint(pos)||!insideWorldBorder(pos)){rejectedByRules++;return;}
            Placement old=planned.get(pos);
            if(old!=null){
                if(old.state().equals(st)&&old.onlyIfAir()==onlyAir)return;
                Placement replacement=new Placement(pos,st,onlyAir,old.generation()+1);
                planned.put(pos,replacement);
                // Keep the replacement queued. The old queue entry is discarded as stale by tick().
                sectors.computeIfAbsent(sectorKey(pos),k->new ArrayDeque<>()).addLast(replacement);
                return;
            }
            Placement p=new Placement(pos,st,onlyAir,0);planned.put(pos,p);long key=sectorKey(pos);sectors.computeIfAbsent(key,k->new ArrayDeque<>()).addLast(p);
            if(profile!=null && profile.portal() && Registries.BLOCK.getId(st.getBlock()).getPath().equals("fire")) portalIgnitions.add(new BlockPos(pos.getX(),pos.getY(),pos.getZ()));
        }
        private boolean isAllowed(BlockState st){return isVanilla(st)&&(st.isAir()||isAllowedPalette(st))&&(!profileRulesReject(st));}
        private boolean profileRulesReject(BlockState st){
            if(st.isAir())return false;
            if(profile!=null && profile.flammableOnly() && st.getFluidState().isEmpty() && !st.isBurnable())return true;
            if(profile!=null && profile.forbidEnd()){
                String path=Registries.BLOCK.getId(st.getBlock()).getPath();
                if(path.startsWith("end_")||path.startsWith("end_stone")||path.startsWith("purpur")||path.startsWith("chorus")
                        ||path.endsWith("_shulker_box")||path.equals("shulker_box")||path.equals("dragon_egg")
                        ||path.equals("dragon_head")||path.equals("dragon_wall_head")||path.equals("end_portal")
                        ||path.equals("end_gateway")||path.equals("end_rod")) return true;
            }
            return false;
        }
        private boolean isVanilla(BlockState st){return "minecraft".equals(Registries.BLOCK.getId(st.getBlock()).getNamespace());}
        private boolean isAllowedPalette(BlockState st){if(palette.isEmpty()||st.isAir())return true;Identifier id=Registries.BLOCK.getId(st.getBlock());if(!(Registries.ITEM.get(id) instanceof BlockItem))return true;return palette.containsKey(id.toString());}
        private boolean insideHeight(BlockPos p){return p.getY()>=bottomY&&p.getY()<topY;}
        private boolean insideWorldBorder(BlockPos p){return buildWorld==null||buildWorld.getWorldBorder().contains(p);}
        private boolean withinFootprint(BlockPos p){int radius=profile==null?4096:profile.radius();return Math.abs((long)p.getX()-origin.getX())<=radius&&Math.abs((long)p.getZ()-origin.getZ())<=radius;}
        private long sectorKey(BlockPos p){int sx=p.getX()>>SECTOR_SHIFT,sz=p.getZ()>>SECTOR_SHIFT;return ((long)sx<<32)^(sz&0xffffffffL);}
        private void queueClear(){sectors.clear();planned.clear();reserved.clear();heightCache.clear();portalIgnitions.clear();portalVerificationFailures=0;total=0;done=0;rejectedByRules=0;limitRejected=0;currentSector=Long.MIN_VALUE;}

        void tick(MinecraftServer server){
            if(!loaded){load(server);loaded=true;}
            if(hasPlan && paused && previewTicksLeft>0 && buildWorld!=null){
                pulsePreviewParticles(buildWorld);
                previewTicksLeft--;
                if(previewTicksLeft<=0) clearPreviewEntities();
            }
            if(paused||!hasPlan)return;
            ServerWorld world=buildWorld;
            if(world==null || !world.getRegistryKey().getValue().toString().equals(worldKey)) {
                paused=true;
                recoveryWarning="the saved build dimension is unavailable; construction paused to avoid placing blocks in the wrong dimension";
                save(server);
                return;
            }
            long start=System.nanoTime();int budget=adaptive?adaptiveBudget():speed;int placed=0,processed=0;java.util.Set<Long> chunksLoadedThisTick=new java.util.HashSet<>();
            while(processed<budget&&!sectors.isEmpty()){
                if(currentSector==Long.MIN_VALUE||!sectors.containsKey(currentSector))currentSector=sectors.keySet().iterator().next();
                Deque<Placement> q=sectors.get(currentSector);if(q==null||q.isEmpty()){sectors.remove(currentSector);currentSector=Long.MIN_VALUE;continue;}
                Placement p=q.pollFirst();
                // Count every dequeued entry, including stale duplicate-position entries.
                // Otherwise repeated plan edits could make this loop process an unbounded
                // number of obsolete queue nodes in a single server tick.
                processed++;
                Placement latest=planned.get(p.pos());if(latest!=p)continue;
                int chunkX=p.pos().getX() >> 4, chunkZ=p.pos().getZ() >> 4;
                if(!world.isChunkLoaded(chunkX,chunkZ)) {
                    long chunkKey=((long)chunkX<<32)^(chunkZ&0xffffffffL);
                    if(!chunksLoadedThisTick.contains(chunkKey) && chunksLoadedThisTick.size()>=4) {
                        q.addFirst(p);
                        break; // Bound synchronous chunk loads to four new chunks per server tick.
                    }
                    world.getChunk(chunkX,chunkZ);
                    chunksLoadedThisTick.add(chunkKey);
                    if(!world.isChunkLoaded(chunkX,chunkZ)) {
                        q.addFirst(p);
                        break;
                    }
                }
                if(p.onlyIfAir()&&!world.getBlockState(p.pos()).isAir()){planned.remove(p.pos());done++;continue;}
                world.setBlockState(p.pos(),p.state(),Block.NOTIFY_ALL);
                if(p.state().getBlock() instanceof BannerBlock) applyBannerPatterns(world,p.pos());
                planned.remove(p.pos());done++;placed++;
            }
            lastTickPlacements=placed; lastTickNanos=System.nanoTime()-start;
            if(done>=total && planned.isEmpty()){done=total;paused=true;sectors.clear();portalVerificationFailures=verifyPortals(world);save(server);}
            else if(sectors.isEmpty() && !planned.isEmpty()) { paused=true; recoveryWarning="construction queue ended with "+planned.size()+" pending placement(s); plan paused instead of falsely reporting completion"; save(server); }
            else if(server.getTicks()-lastSaveTick>=SAVE_INTERVAL)save(server);
        }
        private int adaptiveBudget(){
            if(lastTickNanos>45_000_000L)return Math.max(1,(int)Math.floor(speed*0.50));
            if(lastTickNanos>35_000_000L)return Math.max(1,(int)Math.floor(speed*0.70));
            if(lastTickNanos>25_000_000L)return Math.max(1,(int)Math.floor(speed*0.85));
            if(lastTickNanos<10_000_000L)return Math.min(20_000,(int)Math.ceil(speed*1.10));
            return speed;
        }

        private void skipCompleted(long count){
            if(count<=0)return;
            long skipped=0;
            outer: for(Deque<Placement> q:sectors.values()) {
                while(!q.isEmpty() && skipped<count){Placement p=q.pollFirst(); planned.remove(p.pos()); skipped++;}
                if(skipped>=count)break outer;
            }
        }

        private String validateRules(){
            if(profile==null)return "No interpreted build profile exists.";
            if(profile.flammableOnly() && profile.portal())return "A functional Nether portal requires non-flammable obsidian, which conflicts with the flammable-only rule. Remove one of those requirements and rebuild the plan.";
            if(profile.harbor() && harborFacing < 0 && !RegionalLayoutPlanner.isUnderwaterRequest(prompt)) return "No nearby water was found for the requested harbor. Move the planning location closer to a coast or river.";
            if(total>MAX_PLAN_BLOCKS || limitRejected>0)return "Plan exceeds the 6,000,000-placement memory safety cap. Reduce the footprint or detail level before retrying.";
            if(rejectedByRules>0)return "The description's material/rule restrictions rejected "+rejectedByRules+" planned placements; the plan was not allowed to silently substitute materials.";
            for(Placement p:planned.values())if(!isVanilla(p.state())||!insideHeight(p.pos())||!withinFootprint(p.pos())||!insideWorldBorder(p.pos())||profileRulesReject(p.state()))return "Plan contains an invalid block or coordinate.";
            if(!palette.isEmpty()){
                Map<String,Long> required = new HashMap<>();
                for(Placement p:planned.values()){
                    if(p.state().isAir()) continue;
                    Identifier blockId=Registries.BLOCK.getId(p.state().getBlock());
                    if(!(Registries.ITEM.get(blockId) instanceof BlockItem)) continue;
                    String id=blockId.toString();
                    if(!palette.containsKey(id))return "The active inventory palette does not contain the required block type: "+id+". Run /aibuilder palette again or use /aibuilder palette_clear.";
                    required.merge(id,1L,Long::sum);
                }
                for(Map.Entry<String,Long> e:required.entrySet()) {
                    int available=palette.getOrDefault(e.getKey(),0);
                    if(e.getValue()>available) return "Inventory palette quantity is too small for "+e.getKey()+": plan needs "+e.getValue()+" placements but the captured inventory has "+available+". Carry more blocks or disable the palette.";
                }
            }
            return null;
        }

        private int error(ServerCommandSource s,String msg){s.sendError(Text.literal("BABT: "+msg));return 0;}
        private BlockPos blockPosition(ServerCommandSource s){return BlockPos.ofFloored(s.getPosition());}

        private Path planSnapshotPath(MinecraftServer server) {
            return server.getSavePath(WorldSavePath.ROOT).resolve("babt/plan.bin.gz");
        }

        /** Persist the exact full plan once at creation. Progress saves store the completed count; restart restores this plan and skips that many queued placements. */
        private void savePlanSnapshot(MinecraftServer server) throws IOException {
            Path out=planSnapshotPath(server), tmp=out.resolveSibling("plan.bin.gz.tmp");
            Files.createDirectories(out.getParent());
            long count=0;
            for(Deque<Placement> q:sectors.values()) for(Placement p:q) if(planned.get(p.pos())==p) count++;
            try(DataOutputStream data=new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp))))) {
                data.writeInt(1); data.writeLong(count);
                for(Deque<Placement> q:sectors.values()) for(Placement p:q) {
                    if(planned.get(p.pos())!=p) continue;
                    data.writeInt(p.pos().getX()); data.writeInt(p.pos().getY()); data.writeInt(p.pos().getZ());
                    data.writeBoolean(p.onlyIfAir()); data.writeUTF(Registries.BLOCK.getId(p.state().getBlock()).toString());
                    Map<Property<?>,Comparable<?>> entries=p.state().getEntries(); data.writeShort(entries.size());
                    for(Map.Entry<Property<?>,Comparable<?>> e:entries.entrySet()) {
                        data.writeUTF(e.getKey().getName()); data.writeUTF(propertyValueName(e.getKey(),e.getValue()));
                    }
                }
            }
            Files.move(tmp,out,StandardCopyOption.REPLACE_EXISTING);
        }

        @SuppressWarnings({"unchecked","rawtypes"})
        private String propertyValueName(Property property, Comparable value) { return property.name(value); }

        @SuppressWarnings({"unchecked","rawtypes"})
        private BlockState withPropertyValue(BlockState state, Property property, String value) {
            java.util.Optional parsed=property.parse(value);
            return parsed.isPresent()?state.with(property,(Comparable)parsed.get()):state;
        }

        private boolean restorePlanSnapshot(MinecraftServer server,long savedDone,long savedTotal) throws IOException {
            Path path=planSnapshotPath(server); if(!Files.exists(path)) return false;
            queueClear();
            try(DataInputStream data=new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(path))))) {
                int version=data.readInt(); if(version!=1) return false;
                long count=data.readLong(); if(count<0 || count>MAX_PLAN_BLOCKS || savedDone<0 || savedDone>count || (savedTotal>0 && savedTotal!=count)) return false;
                for(long i=0;i<count;i++) {
                    BlockPos pos=new BlockPos(data.readInt(),data.readInt(),data.readInt()); boolean onlyAir=data.readBoolean();
                    Identifier id=Identifier.of(data.readUTF()); BlockState state=Registries.BLOCK.get(id).getDefaultState();
                    int properties=data.readUnsignedShort();
                    for(int n=0;n<properties;n++) {
                        String name=data.readUTF(), value=data.readUTF(); Property<?> property=state.getBlock().getStateManager().getProperty(name);
                        if(property!=null) state=withPropertyValue(state,property,value);
                    }
                    Placement placement=new Placement(pos,state,onlyAir,0); planned.put(pos,placement); sectors.computeIfAbsent(sectorKey(pos),k->new ArrayDeque<>()).addLast(placement);
                    if(profile!=null && profile.portal() && Registries.BLOCK.getId(state.getBlock()).getPath().equals("fire")) portalIgnitions.add(pos);
                }
            }
            total=savedTotal>0?savedTotal:planned.size(); done=savedDone; skipCompleted(savedDone);
            return true;
        }

        private boolean portalNearby(ServerWorld world, BlockPos ignition) {
            // Nether portals can form on either the X or Z axis; scan both orientations.
            for (int axis = 0; axis < 2; axis++) {
                for (int lateral = -3; lateral <= 3; lateral++) {
                    for (int y = 0; y <= 6; y++) {
                        BlockPos sample = axis == 0
                                ? ignition.add(lateral, y, 0)
                                : ignition.add(0, y, lateral);
                        if (Registries.BLOCK.getId(world.getBlockState(sample).getBlock()).getPath().equals("nether_portal")) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        private int verifyPortals(ServerWorld world) {
            if (portalIgnitions.isEmpty()) return 0;
            int failures = 0;
            for (BlockPos ignition : portalIgnitions) {
                if (portalNearby(world, ignition)) continue;
                // Re-ignite once: clear the cell then place fire so the frame can form.
                world.setBlockState(ignition, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
                world.setBlockState(ignition, Registries.BLOCK.get(Identifier.of("minecraft:fire")).getDefaultState(), Block.NOTIFY_ALL);
                if (!portalNearby(world, ignition)) failures++;
            }
            return failures;
        }

        void save(MinecraftServer server){
            try{
                Path root=server.getSavePath(WorldSavePath.ROOT).resolve("babt");Files.createDirectories(root);
                Path tmp=root.resolve("state.tmp"), out=root.resolve("state.txt");
                List<String> lines=new ArrayList<>();lines.add("version=1");lines.add("hasPlan="+hasPlan);lines.add("paused="+paused);lines.add("prompt="+prompt.replace("\n"," "));lines.add("name="+civilizationName.replace("\n"," "));lines.add("banner="+bannerItem);lines.add("bannerData="+bannerData);lines.add("profile="+(profile==null?"":profile.encode()));lines.add("world="+worldKey);lines.add("origin="+origin.getX()+","+origin.getY()+","+origin.getZ());lines.add("done="+done);lines.add("total="+total);lines.add("speed="+speed);lines.add("portalFailures="+portalVerificationFailures);lines.add("palette="+palette.entrySet().stream().map(e -> e.getKey()+"="+e.getValue()).collect(java.util.stream.Collectors.joining(";")));
                Files.write(tmp,lines,StandardCharsets.UTF_8);Files.move(tmp,out,StandardCopyOption.REPLACE_EXISTING);lastSaveTick=server.getTicks();
                // Sectorized progress manifest: the pending work stays grouped by 128x128 sector.
                Path manifest=root.resolve("sectors.txt");List<String> m=new ArrayList<>();for(Map.Entry<Long,Deque<Placement>> e:sectors.entrySet())m.add(e.getKey()+"="+e.getValue().size());Files.write(manifest,m,StandardCharsets.UTF_8);
            }catch(IOException ignored){}
        }
        private void restoreBannerPatterns(MinecraftServer server) {
            bannerPatterns=BannerPatternsComponent.DEFAULT;
            if (bannerData.isBlank()) return;
            try {
                String json=new String(java.util.Base64.getDecoder().decode(bannerData),StandardCharsets.UTF_8);
                bannerPatterns=BannerPatternsComponent.CODEC.parse(RegistryOps.of(JsonOps.INSTANCE,server.getRegistryManager()),JsonParser.parseString(json)).getOrThrow();
            } catch (RuntimeException ignored) { bannerPatterns=BannerPatternsComponent.DEFAULT; }
        }

        private void load(MinecraftServer server){
            // Metadata is loaded defensively. New-format saves restore the exact full-plan snapshot;
            // only older saves without a snapshot use deterministic prompt regeneration.
            try{Path p=server.getSavePath(WorldSavePath.ROOT).resolve("babt/state.txt");if(!Files.exists(p))return;Map<String,String> m=new HashMap<>();for(String l:Files.readAllLines(p)) {int i=l.indexOf('=');if(i>0)m.put(l.substring(0,i),l.substring(i+1));}if(!Boolean.parseBoolean(m.getOrDefault("hasPlan","false")))return;prompt=m.getOrDefault("prompt","");civilizationName=m.getOrDefault("name","");bannerItem=m.getOrDefault("banner","");bannerData=m.getOrDefault("bannerData","");restoreBannerPatterns(server);worldKey=m.getOrDefault("world",worldKey);String[] o=m.getOrDefault("origin","0,0,0").split(",");if(o.length==3)origin=new BlockPos(Integer.parseInt(o[0]),Integer.parseInt(o[1]),Integer.parseInt(o[2]));profile=m.containsKey("profile")&&!m.get("profile").isBlank()?BuildProfile.decode(m.get("profile")):BuildProfile.interpret(prompt); String savedPalette=m.getOrDefault("palette",""); if(!savedPalette.isBlank()) { for(String entry:savedPalette.split(";")) { if(entry.isBlank()) continue; int eq=entry.lastIndexOf('='); if(eq>0) { try { palette.put(entry.substring(0,eq),Math.max(0,Integer.parseInt(entry.substring(eq+1)))); } catch(NumberFormatException ignored) { palette.put(entry,1); } } else palette.put(entry,1); } } buildWorld=server.getWorld(RegistryKey.of(RegistryKeys.WORLD, Identifier.of(worldKey))); if(buildWorld==null) throw new IOException("saved build dimension is unavailable: "+worldKey); bottomY=buildWorld.getBottomY(); topY=buildWorld.getTopYInclusive(); hasPlan=true; paused=true;
                done=Long.parseLong(m.getOrDefault("done","0")); total=Long.parseLong(m.getOrDefault("total","0")); portalVerificationFailures=Integer.parseInt(m.getOrDefault("portalFailures","0"));
                if(done<total && !prompt.isBlank()) {
                    long savedDone=done, savedTotal=total;
                    if(!restorePlanSnapshot(server,savedDone,savedTotal)) {
                        // Legacy archives have no exact snapshot; regenerate only as a compatibility fallback.
                        queueClear(); ArchitecturePlanner planner=newPlanner(); planner.build(origin,profile,prompt);
                        long regeneratedTotal=planned.size();
                        if(savedDone>regeneratedTotal) throw new IOException("saved progress exceeds regenerated plan size");
                        total=regeneratedTotal; done=savedDone; skipCompleted(savedDone);
                    }
                }
            }
            catch(Exception ex){
                queueClear(); hasPlan=false; paused=true; done=total=0;
                recoveryWarning="saved plan could not be recovered ("+ex.getClass().getSimpleName()+"); no placements will run until a new plan is created";
                save(server);
            }
        }
    }

    private record Placement(BlockPos pos,BlockState state,boolean onlyIfAir,int generation){}
}
