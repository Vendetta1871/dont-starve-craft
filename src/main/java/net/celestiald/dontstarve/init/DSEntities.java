package net.celestiald.dontstarve.init;

import java.util.function.Supplier;
import net.celestiald.dontstarve.DontStarveCraft;
import net.celestiald.dontstarve.entity.DSBird;
import net.celestiald.dontstarve.entity.DSButterfly;
import net.celestiald.dontstarve.entity.DSRabbit;
import net.celestiald.dontstarve.entity.DSSpider;
import net.celestiald.dontstarve.entity.DSBee;
import net.celestiald.dontstarve.entity.Hound;
import net.celestiald.dontstarve.entity.SpiderQueen;
import net.celestiald.dontstarve.entity.SpiderWarrior;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DSEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, DontStarveCraft.MODID);

    /** Hound (DST "hound"): the hound-wave hunter. */
    public static final Supplier<EntityType<Hound>> HOUND = ENTITIES.register("hound",
            () -> EntityType.Builder.of(Hound::new, MobCategory.MONSTER)
                    .sized(0.7F, 0.85F)
                    .clientTrackingRange(10)
                    .build("hound"));

    /** Spider (DST "spider"): the spider den's children. */
    public static final Supplier<EntityType<DSSpider>> SPIDER = ENTITIES.register("spider",
            () -> EntityType.Builder.of(DSSpider::new, MobCategory.MONSTER)
                    .sized(1.4F, 0.9F)
                    .clientTrackingRange(8)
                    .build("spider"));

    /** Beefalo (DST "beefalo"): the herd animal. */
    public static final Supplier<EntityType<net.celestiald.dontstarve.entity.Beefalo>> BEEFALO = ENTITIES.register("beefalo",
            () -> EntityType.Builder.of(net.celestiald.dontstarve.entity.Beefalo::new, MobCategory.CREATURE)
                    .sized(0.9F, 1.4F)
                    .clientTrackingRange(10)
                    .build("beefalo"));

    /** Baby beefalo (DST "babybeefalo"). */
    public static final Supplier<EntityType<net.celestiald.dontstarve.entity.BabyBeefalo>> BABYBEEFALO = ENTITIES.register("babybeefalo",
            () -> EntityType.Builder.of(net.celestiald.dontstarve.entity.BabyBeefalo::new, MobCategory.CREATURE)
                    .sized(0.9F, 1.4F)
                    .clientTrackingRange(10)
                    .build("babybeefalo"));

    /** Pig Man (DST "pigman", also the werepig). */
    public static final Supplier<EntityType<net.celestiald.dontstarve.entity.Pig>> PIGMAN = ENTITIES.register("pigman",
            () -> EntityType.Builder.of(net.celestiald.dontstarve.entity.Pig::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(10)
                    .build("pigman"));

    /** Pig King (DST "pigking"). */
    public static final Supplier<EntityType<net.celestiald.dontstarve.entity.PigKing>> PIGKING = ENTITIES.register("pigking",
            () -> EntityType.Builder.of(net.celestiald.dontstarve.entity.PigKing::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(10)
                    .build("pigking"));

    /** Spider Warrior (DST "spider_warrior"): the tough defender of tier 2+ dens. */
    public static final Supplier<EntityType<SpiderWarrior>> SPIDER_WARRIOR = ENTITIES.register("spider_warrior",
            () -> EntityType.Builder.of(SpiderWarrior::new, MobCategory.MONSTER)
                    .sized(1.8F, 1.2F)
                    .clientTrackingRange(8)
                    .build("spider_warrior"));

    /** Spider Queen (DST "spiderqueen"): what a large den bursts into. */
    public static final Supplier<EntityType<SpiderQueen>> SPIDER_QUEEN = ENTITIES.register("spiderqueen",
            () -> EntityType.Builder.of(SpiderQueen::new, MobCategory.MONSTER)
                    .sized(3.6F, 2.3F)
                    .clientTrackingRange(10)
                    .build("spiderqueen"));

    /** Bee (DST "bee"): the worker of beehives and bee boxes. */
    public static final Supplier<EntityType<DSBee>> BEE = ENTITIES.register("bee",
            () -> EntityType.Builder.of(DSBee::new, MobCategory.CREATURE)
                    .sized(0.7F, 0.6F)
                    .clientTrackingRange(8)
                    .build("bee"));

    /** Killer Bee (DST "killerbee"): the fighting bee. */
    public static final Supplier<EntityType<DSBee>> KILLERBEE = ENTITIES.register("killerbee",
            () -> EntityType.Builder.of(DSBee::new, MobCategory.MONSTER)
                    .sized(0.7F, 0.6F)
                    .clientTrackingRange(8)
                    .build("killerbee"));

    /** Rabbit (DST "rabbit"): the rabbit hole's child. */
    public static final Supplier<EntityType<DSRabbit>> RABBIT = ENTITIES.register("rabbit",
            () -> EntityType.Builder.of(DSRabbit::new, MobCategory.CREATURE)
                    .sized(0.4F, 0.5F)
                    .clientTrackingRange(8)
                    .build("rabbit"));

    /** Crow (DST "crow"): the bird of rocky and bare ground. */
    public static final Supplier<EntityType<DSBird>> CROW = ENTITIES.register("crow",
            () -> EntityType.Builder.of(DSBird::new, MobCategory.AMBIENT)
                    .sized(0.4F, 0.5F)
                    .clientTrackingRange(8)
                    .build("crow"));

    /** Redbird (DST "robin"): the bird of the meadow. */
    public static final Supplier<EntityType<DSBird>> ROBIN = ENTITIES.register("robin",
            () -> EntityType.Builder.of(DSBird::new, MobCategory.AMBIENT)
                    .sized(0.4F, 0.5F)
                    .clientTrackingRange(8)
                    .build("robin"));

    /** Snowbird (DST "robin_winter"): the Redbird in winter. */
    public static final Supplier<EntityType<DSBird>> ROBIN_WINTER = ENTITIES.register("robin_winter",
            () -> EntityType.Builder.of(DSBird::new, MobCategory.AMBIENT)
                    .sized(0.4F, 0.5F)
                    .clientTrackingRange(8)
                    .build("robin_winter"));

    /** Butterfly (DST "butterfly"): flutters between flowers by day. */
    public static final Supplier<EntityType<DSButterfly>> BUTTERFLY = ENTITIES.register("butterfly",
            () -> EntityType.Builder.of(DSButterfly::new, MobCategory.AMBIENT)
                    .sized(0.3F, 0.3F)
                    .clientTrackingRange(8)
                    .build("butterfly"));

    private DSEntities() {
    }
}
