package ravex.modules.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import ravex.event.Subscribe;
import ravex.event.player.DeathEvent;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.utility.misc.EntityUtility;
import ravex.utility.sound.SoundUtility;

import java.util.concurrent.ThreadLocalRandom;

@Module(name = "KillEffects", category = "Render")
public class KillEffects {
    private static final long STREAK_TIMEOUT_MS = 10_000L;

    @Parameter(name = "Effect", modes = {"Lightning", "Fire", "Both", "None"})
    public String effect = "Lightning";
    @Parameter(name = "Players")
    public boolean players = true;
    @Parameter(name = "Monsters")
    public boolean monsters = false;
    @Parameter(name = "Animals")
    public boolean animals = false;

    @Parameter(name = "Sound", group = true)
    public boolean soundGroup = false;
    @Parameter(name = "SoundMode", modes = {
        "Killstreak", "MonsterKill", "DoubleKill", "TripleKill",
        "UltraKill", "FirstBlood", "Rampage", "Godlike", "Headshot", "Random"
    }, visible = "soundGroup")
    public String soundMode = "Killstreak";
    @Parameter(name = "SoundVolume", min = 0.1, max = 2.0, step = 0.1, visible = "soundGroup")
    public double soundVolume = 1.0;

    private int killStreak = 0;
    private long lastKillMs = 0L;

    public void onEnable() {
        killStreak = 0;
        lastKillMs = 0L;
    }

    @Subscribe
    public void onDeath(DeathEvent event) {
        if (!Modules.enabled(KillEffects.class)) return;
        LivingEntity living = event.getEntity();
        if (living == null || living == MinecraftWrapper.getWrapper().getPlayer()) return;
        if (!shouldAffect(living)) return;
        ClientLevel level = (ClientLevel) living.level();
        if (level == null) return;

        String eff = effect;
        if ("Lightning".equals(eff) || "Both".equals(eff)) {
            spawnLightning(level, living.getX(), living.getY(), living.getZ());
        }
        if ("Fire".equals(eff) || "Both".equals(eff)) {
            spawnFireParticles(level, living.getX(), living.getY(), living.getZ());
        }

        if (soundGroup) {
            playKillAnnouncement();
        }
    }

    private void playKillAnnouncement() {
        long now = System.currentTimeMillis();
        if (now - lastKillMs > STREAK_TIMEOUT_MS) {
            killStreak = 0;
        }
        killStreak++;
        lastKillMs = now;

        SoundEvent chosen = switch (soundMode) {
            case "FirstBlood" -> SoundUtility.KILL_FIRSTBLOOD;
            case "DoubleKill" -> SoundUtility.KILL_DOUBLEKILL;
            case "TripleKill" -> SoundUtility.KILL_TRIPLEKILL;
            case "UltraKill" -> SoundUtility.KILL_ULTRAKILL;
            case "MonsterKill" -> SoundUtility.KILL_MONSTERKILL;
            case "Rampage" -> SoundUtility.KILL_RAMPAGE;
            case "Godlike" -> SoundUtility.KILL_GODLIKE;
            case "Headshot" -> SoundUtility.KILL_HEADSHOT;
            case "Random" -> {
                SoundEvent[] pool = {
                    SoundUtility.KILL_FIRSTBLOOD,
                    SoundUtility.KILL_DOUBLEKILL,
                    SoundUtility.KILL_TRIPLEKILL,
                    SoundUtility.KILL_ULTRAKILL,
                    SoundUtility.KILL_MONSTERKILL,
                    SoundUtility.KILL_RAMPAGE,
                    SoundUtility.KILL_GODLIKE,
                    SoundUtility.KILL_HEADSHOT
                };
                yield pool[ThreadLocalRandom.current().nextInt(pool.length)];
            }
            default -> switch (killStreak) {
                case 1 -> SoundUtility.KILL_FIRSTBLOOD;
                case 2 -> SoundUtility.KILL_DOUBLEKILL;
                case 3 -> SoundUtility.KILL_TRIPLEKILL;
                case 4 -> SoundUtility.KILL_ULTRAKILL;
                case 5 -> SoundUtility.KILL_MONSTERKILL;
                case 6 -> SoundUtility.KILL_RAMPAGE;
                default -> SoundUtility.KILL_GODLIKE;
            };
        };

        SoundUtility.playKillSound(chosen, (float) soundVolume);
    }

    private boolean shouldAffect(LivingEntity e) {
        if (EntityUtility.isPlayer(e) && players) return true;
        if (EntityUtility.isHostile(e) && monsters) return true;
        if (EntityUtility.isPassive(e) && animals) return true;
        return false;
    }

    private void spawnLightning(ClientLevel level, double x, double y, double z) {
        LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
        bolt.setPos(x, y, z);
        bolt.setVisualOnly(true);
        level.addEntity(bolt);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        level.playLocalSound(x, y, z,
            SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
            10000.0F, 0.8F + rnd.nextFloat() * 0.2F, false);
        level.playLocalSound(x, y, z,
            SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.WEATHER,
            2.0F, 0.5F + rnd.nextFloat() * 0.2F, false);
    }

    private void spawnFireParticles(ClientLevel level, double x, double y, double z) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 20; i++) {
            double dx = (rnd.nextDouble() - 0.5) * 2.0;
            double dy = rnd.nextDouble() * 2.0;
            double dz = (rnd.nextDouble() - 0.5) * 2.0;
            level.addParticle(ParticleTypes.FLAME,
                x + dx, y + dy, z + dz,
                dx * 0.1, dy * 0.1, dz * 0.1);
        }
    }
}
