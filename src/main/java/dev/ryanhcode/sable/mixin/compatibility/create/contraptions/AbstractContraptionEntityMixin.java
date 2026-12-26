package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.content.contraptions.Contraption;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.api.physics.mass.MassTracker;
import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.physics.floating_block.FloatingBlockCluster;
import dev.ryanhcode.sable.physics.floating_block.FloatingClusterContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import com.zurrtum.create.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={AbstractContraptionEntity.class})
public abstract class AbstractContraptionEntityMixin
extends Entity
implements KinematicContraption {
    @Unique
    private final Vector3d sable$cachedGlobalPosition = new Vector3d();
    @Unique
    private final Object2ObjectMap<BlockPos, BlockSubLevelLiftProvider.LiftProviderContext> sable$liftProviderContexts = new Object2ObjectOpenHashMap();
    @Unique
    private final FloatingClusterContainer sable$floatingClusterContainer = new FloatingClusterContainer();
    @Shadow
    protected Contraption contraption;
    @Unique
    private BoundingBox3i sable$localBounds;
    @Unique
    private MassTracker sable$massTracker;
    @Unique
    private boolean sable$initialized = false;

    public AbstractContraptionEntityMixin(EntityType<?> arg, Level arg2) {
        super(arg, arg2);
    }

    @Shadow
    public abstract Vec3 applyRotation(Vec3 var1, float var2);

    @Shadow
    public abstract Vec3 getPrevAnchorVec();

    @Shadow
    public abstract Vec3 getAnchorVec();

    @Redirect(require = 0, method={"moveCollidedEntitiesOnDisassembly"}, at=@At(value="INVOKE", target="Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;toLocalVector(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 sable$applyTransform(AbstractContraptionEntity instance, Vec3 localVec, float partialTicks) {
        SubLevel subLevel = Sable.HELPER.getContaining((Entity)instance);
        return instance.toLocalVector(subLevel != null ? subLevel.logicalPose().transformPositionInverse(localVec) : localVec, partialTicks);
    }

    @WrapOperation(require = 0, method={"moveCollidedEntitiesOnDisassembly"}, at={@At(value="INVOKE", target="Lnet/minecraft/world/entity/Entity;setPos(DDD)V"), @At(value="INVOKE", target="Lnet/minecraft/world/entity/Entity;teleportTo(DDD)V")})
    private void sable$applyTransform(Entity instance, double x, double y, double z, Operation<Void> original) {
        Vector3d pos = Sable.HELPER.projectOutOfSubLevel(instance.level(), new Vector3d(x, y, z));
        original.call(instance, pos.x, pos.y, pos.z);
    }

    @Inject(require = 0, method={"tick"}, at={@At(value="INVOKE", target="Ljava/util/Map;entrySet()Ljava/util/Set;")}, remap=false)
    private void sable$contraptionInitialize(CallbackInfo ci) {
        Level level;
        if (!this.sable$initialized && (level = this.level()) instanceof ServerLevel) {
            ServerLevel serverLevel = (ServerLevel)level;
            // 诊断日志（debug 级，默认不输出，避免进世界刷屏）
            Sable.LOGGER.debug("[ctrp-diag] init attempt pos={} anchor={} level={}", new Object[]{this.position(), this.getAnchorVec(), level});
            this.sable$buildProperties();
            if (this.sable$massTracker == null || this.sable$massTracker.getCenterOfMass() == null) {
                this.sable$initialized = true;
                Sable.LOGGER.debug("[ctrp-diag] init FAILED (massTracker invalid) pos={} - contraption NOT registered", this.position());
                return;
            }
            this.sable$addToPlot();
            this.sable$addToPipeline(serverLevel);
            this.sable$initialized = true;
            Sable.LOGGER.debug("[ctrp-diag] registered mass={} plotHit={} pos={}", new Object[]{this.sable$massTracker.getMass(), Sable.HELPER.getContaining(this) != null, this.position()});
        }
    }

    @Override
    public Map<BlockPos, BlockSubLevelLiftProvider.LiftProviderContext> sable$liftProviders() {
        return this.sable$liftProviderContexts;
    }

    @Overwrite
    public void saveWithoutId(ValueOutput output) {
        Vec3 vec = this.position();
        List<Entity> passengers = this.getPassengers();
        for (Entity entity : passengers) {
            if (entity instanceof Player) continue;
            entity.removalReason = Entity.RemovalReason.UNLOADED_TO_CHUNK;
            Vec3 prevVec = entity.position();
            entity.setPosRaw(vec.x, prevVec.y, vec.z);
            entity.removalReason = null;
        }
        super.saveWithoutId(output);
    }

    @Unique
    private void sable$buildProperties() {
        Sable.LOGGER.debug("[ctrp-diag] buildProperties: blocks={} (contraption local coords)", this.contraption.getBlocks().size());
        for (Map.Entry entry : this.contraption.getBlocks().entrySet()) {
            BlockPos blockPos = (BlockPos)entry.getKey();
            StructureTemplate.StructureBlockInfo info = (StructureTemplate.StructureBlockInfo)entry.getValue();
            BlockState state = info.state();
            if (state.isAir()) continue;
            if (this.sable$localBounds == null) {
                this.sable$localBounds = new BoundingBox3i(blockPos.getX(), blockPos.getY(), blockPos.getZ(), blockPos.getX(), blockPos.getY(), blockPos.getZ());
            }
            this.sable$localBounds.expandTo(blockPos.getX(), blockPos.getY(), blockPos.getZ());
            Block block = state.getBlock();
            if (block instanceof BlockSubLevelLiftProvider) {
                BlockSubLevelLiftProvider prov = (BlockSubLevelLiftProvider)block;
                BlockSubLevelLiftProvider.LiftProviderContext context = new BlockSubLevelLiftProvider.LiftProviderContext(blockPos, state, Vec3.atLowerCornerOf((Vec3i)prov.sable$getNormal(state).getUnitVec3i()));
                this.sable$liftProviderContexts.put(blockPos, context);
            }
            if (PhysicsBlockPropertyHelper.getFloatingMaterial(state) == null) continue;
            this.sable$floatingClusterContainer.addFloatingBlock(state, new Vector3d((double)blockPos.getX(), (double)blockPos.getY(), (double)blockPos.getZ()));
        }
        if (this.sable$localBounds == null) {
            Sable.LOGGER.debug("[ctrp-diag] buildProperties FAIL localBounds=null (empty blocks)");
            this.sable$massTracker = null;
            return;
        }
        this.sable$massTracker = MassTracker.build(this.sable$blockGetter(), (BoundingBox3ic)this.sable$localBounds);
        if (this.sable$massTracker.isInvalid()) {
            Sable.LOGGER.debug("[ctrp-diag] buildProperties FAIL massTracker invalid (bounds={})", this.sable$localBounds);
            this.sable$massTracker = null;
            return;
        }
        Vector3d temp = this.sable$massTracker.getCenterOfMass().negate(new Vector3d()).add(0.5, 0.5, 0.5);
        for (FloatingBlockCluster cluster : this.sable$floatingClusterContainer.clusters) {
            cluster.getBlockData().translateOrigin((Vector3dc)temp);
        }
    }

    @Unique
    private void sable$addToPlot() {
        SubLevel subLevel = Sable.HELPER.getContaining(this);
        if (subLevel != null) {
            ServerSubLevel serverSubLevel = (ServerSubLevel)subLevel;
            serverSubLevel.getPlot().addContraption(this);
            Sable.LOGGER.debug("[ctrp-diag] addToPlot: plotHit=true subLevel={}", serverSubLevel.getUniqueId());
        } else {
            Sable.LOGGER.debug("[ctrp-diag] addToPlot: plotHit=false (containing subLevel=null)");
        }
    }

    @Unique
    private void sable$removeFromPlot() {
        SubLevel subLevel = Sable.HELPER.getContaining(this);
        if (subLevel != null) {
            ServerSubLevel serverSubLevel = (ServerSubLevel)subLevel;
            serverSubLevel.getPlot().removeContraption(this);
        }
    }

    public void setRemoved(Entity.RemovalReason removalReason) {
        Level level = this.level();
        if (level instanceof ServerLevel) {
            ServerLevel serverLevel = (ServerLevel)level;
            this.sable$removeFromPlot();
            this.sable$removeFromPipeline(serverLevel);
        }
        super.setRemoved(removalReason);
    }

    @Unique
    private void sable$addToPipeline(ServerLevel serverLevel) {
        SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.require((Level)serverLevel);
        physics.getPipeline().add(this);
    }

    @Unique
    private void sable$removeFromPipeline(ServerLevel serverLevel) {
        SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.require((Level)serverLevel);
        physics.getPipeline().remove(this);
    }

    @Override
    public void sable$getLocalBounds(BoundingBox3i bounds) {
        bounds.set((BoundingBox3ic)this.sable$localBounds);
    }

    @Override
    public BlockGetter sable$blockGetter() {
        return this.contraption.getContraptionWorld();
    }

    @Override
    public MassTracker sable$getMassTracker() {
        return this.sable$massTracker;
    }

    @Override
    public Vector3dc sable$getPosition(double partialTick) {
        Vec3 localVec = JOMLConversion.toMojang((Vector3dc)this.sable$massTracker.getCenterOfMass());
        Vec3 anchor = this.getPrevAnchorVec().lerp(this.getAnchorVec(), partialTick);
        Vec3 rotationOffset = VecHelper.getCenterOf((Vec3i)BlockPos.ZERO);
        localVec = localVec.subtract(rotationOffset);
        localVec = this.applyRotation(localVec, (float)partialTick);
        localVec = localVec.add(rotationOffset).add(anchor);
        return JOMLConversion.toJOML((Position)localVec, (Vector3d)this.sable$cachedGlobalPosition);
    }

    @Override
    public Quaterniond sable$getOrientation(double partialTick) {
        Matrix3d matrix = new Matrix3d();
        Vector3d tempColumn = new Vector3d();
        for (int i = 0; i < 3; ++i) {
            matrix.getColumn(i, tempColumn);
            Vec3 transformed = this.applyRotation(JOMLConversion.toMojang((Vector3dc)tempColumn), (float)partialTick);
            matrix.setColumn(i, transformed.x, transformed.y, transformed.z);
        }
        return matrix.getNormalizedRotation(new Quaterniond());
    }

    @Override
    public boolean sable$isValid() {
        return !this.isRemoved();
    }

    @Override
    public boolean sable$shouldCollide() {
        return true;
    }

    @Override
    public FloatingClusterContainer sable$getFloatingClusterContainer() {
        return this.sable$floatingClusterContainer;
    }
}

