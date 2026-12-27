package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.math.Axis;
import de.raindancer118.damascium.shaders.RenderStage;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Shading;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the shader pack where in the picture Minecraft is. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	/** Minecraft tells its profiler at the start of each part of the picture what comes next. */
	private static final String NEXT_PART = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V";
	private static final String SUNRISE_COLOR = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F";

	/** A pack paints over every pixel of Minecraft's own picture in the end, so nobody sees the color it is cleared with. */
	@ModifyArg(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V", remap = false),
			index = 0)
	private int damascium$clearOnlyDepth(int buffers) {
		return Shading.isOn() ? GL11C.GL_DEPTH_BUFFER_BIT : buffers;
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V",
					shift = At.Shift.AFTER,
					remap = false))
	private void damascium$begin(DeltaTracker delta, boolean outline, Camera camera, GameRenderer game, LightTexture light, Matrix4f view,
			Matrix4f projection, CallbackInfo ci) {
		Frame.begin(delta.getGameTimeDeltaPartialTick(true), camera, view, projection);
		Frame.stage(RenderStage.CUSTOM_SKY);
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$leave(ClientLevel next, CallbackInfo ci) {
		if (next == null) {
			Frame.worldLeft();
		}
	}

	@Inject(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FogRenderer;levelFogColor()V"))
	private void damascium$sky(CallbackInfo ci) {
		Frame.stage(RenderStage.SKY);
	}

	@Inject(
			method = "renderSky",
			at = @At(value = "INVOKE", target = SUNRISE_COLOR))
	private void damascium$sunset(CallbackInfo ci) {
		Frame.stage(RenderStage.SUNSET);
	}

	@Inject(
			method = "renderSky",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;SUN_LOCATION:Lnet/minecraft/resources/ResourceLocation;"))
	private void damascium$sun(CallbackInfo ci) {
		Frame.stage(RenderStage.SUN);
	}

	@Inject(
			method = "renderSky",
			at = @At(
					value = "FIELD",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;MOON_LOCATION:Lnet/minecraft/resources/ResourceLocation;"))
	private void damascium$moon(CallbackInfo ci) {
		Frame.stage(RenderStage.MOON);
	}

	@Inject(
			method = "renderSky",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getStarBrightness(F)F"))
	private void damascium$stars(CallbackInfo ci) {
		Frame.stage(RenderStage.STARS);
	}

	@Inject(
			method = "renderSky",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/player/LocalPlayer;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"))
	private void damascium$void(CallbackInfo ci) {
		Frame.stage(RenderStage.VOID);
	}

	/** Fog hides Minecraft's sky, a pack mixes both itself. */
	@ModifyVariable(method = "renderSky", at = @At("HEAD"), argsOnly = true)
	private boolean damascium$skyBehindFog(boolean foggy) {
		return foggy && !Frame.isDrawing();
	}

	@ModifyExpressionValue(
			method = "renderSky",
			at = @At(value = "INVOKE", target = SUNRISE_COLOR))
	private float[] damascium$noSunsetInWater(float[] color) {
		return Frame.isInFluid() ? null : color;
	}

	/** The path of the sun is tilted in packs, but only what turns with it. */
	@Inject(
			method = "renderSky",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V",
					ordinal = 0,
					shift = At.Shift.AFTER),
			slice = @Slice(
					from = @At(value = "FIELD", target = "Lcom/mojang/math/Axis;YP:Lcom/mojang/math/Axis;", opcode = Opcodes.GETSTATIC)))
	private void damascium$tilt(CallbackInfo ci, @Local PoseStack pose) {
		float angle = Frame.sunPathRotation();
		if (angle != 0) {
			pose.mulPose(Axis.ZP.rotationDegrees(angle));
		}
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=fog"))
	private void damascium$afterSky(CallbackInfo ci) {
		Frame.stage(RenderStage.NONE);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=terrain"))
	private void damascium$terrain(CallbackInfo ci) {
		Frame.beforeTerrain();
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=entities"))
	private void damascium$entities(CallbackInfo ci) {
		Frame.stage(RenderStage.ENTITIES);
	}

	/** The shadow map has just been filled with the same. */
	@WrapWithCondition(
			method = "renderEntity",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;"
							+ "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
	private boolean damascium$repeat(EntityRenderDispatcher dispatcher, Entity entity, double x, double y, double z, float yaw,
			float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
		return !Frame.repeat(entity, x, y, z, yaw, partialTick, pose, buffers, light);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=blockentities"))
	private void damascium$blockEntities(CallbackInfo ci) {
		Frame.stage(RenderStage.BLOCK_ENTITIES);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=destroyProgress"))
	private void damascium$cracks(CallbackInfo ci) {
		Frame.stage(RenderStage.DESTROY);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=outline"))
	private void damascium$outline(CallbackInfo ci) {
		Frame.stage(RenderStage.OUTLINE);
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/debug/DebugRenderer;"
							+ "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;DDD)V"))
	private void damascium$debug(CallbackInfo ci) {
		Frame.stage(RenderStage.DEBUG);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=translucent"))
	private void damascium$translucent(CallbackInfo ci) {
		Frame.beforeTranslucent();
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=particles"))
	private void damascium$particles(CallbackInfo ci) {
		Frame.stage(RenderStage.PARTICLES);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=clouds"))
	private void damascium$clouds(CallbackInfo ci) {
		Frame.stage(RenderStage.CLOUDS);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE_STRING", target = NEXT_PART, args = "ldc=weather"))
	private void damascium$weather(CallbackInfo ci) {
		Frame.stage(RenderStage.RAIN_SNOW);
	}

	@ModifyArg(
			method = "renderSnowAndRain",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V", ordinal = 0, remap = false))
	private boolean damascium$rainDepth(boolean isWritten) {
		return isWritten || Frame.hasDeepRain();
	}

	/** With the setting for few particles Minecraft leaves out exactly the drops, the sound stays. */
	@ModifyExpressionValue(
			method = "tickRain",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 1))
	private Object damascium$drops(Object particles) {
		return Frame.hidesDrops() ? ParticleStatus.MINIMAL : particles;
	}

	@Inject(
			method = "renderLevel",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/LevelRenderer;renderWorldBorder(Lnet/minecraft/client/Camera;)V"))
	private void damascium$border(CallbackInfo ci) {
		Frame.stage(RenderStage.WORLD_BORDER);
	}

	@Inject(
			method = "renderLevel",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;entitiesForRendering()Ljava/lang/Iterable;"))
	private void damascium$earlyParticles(DeltaTracker delta, boolean outline, Camera camera, GameRenderer game, LightTexture light,
			Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		Frame.earlyParticles(light);
	}

	@Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
	private void damascium$hideClouds(CallbackInfo ci) {
		if (Frame.hidesClouds()) {
			ci.cancel();
		}
	}

	/** The pack's program is still bound, and the place of this uniform belongs to something else there. */
	@WrapWithCondition(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/shaders/Uniform;upload()V"))
	private boolean damascium$place(Uniform offset) {
		return !Frame.isDrawing();
	}

	@WrapWithCondition(
			method = "renderSectionLayer",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;draw()V"))
	private boolean damascium$section(VertexBuffer buffer, @Local(argsOnly = true) RenderType type,
			@Local(argsOnly = true, ordinal = 0) double x,
			@Local(argsOnly = true, ordinal = 1) double y, @Local(argsOnly = true, ordinal = 2) double z,
			@Local(argsOnly = true, ordinal = 0) Matrix4f view,
			@Local(argsOnly = true, ordinal = 1) Matrix4f projection, @Local SectionRenderDispatcher.RenderSection section,
			@Local ShaderInstance shader) {
		BlockPos origin = section.getOrigin();
		if (Frame.section(buffer, type, (float) (origin.getX() - x), (float) (origin.getY() - y), (float) (origin.getZ() - z), view,
				projection, shader)) {
			return false;
		}
		if (Frame.isDrawing() && shader.CHUNK_OFFSET != null) {
			shader.CHUNK_OFFSET.upload();
		}
		return true;
	}

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void damascium$blockChanged(BlockGetter level, BlockPos pos, BlockState before, BlockState now, int flags, CallbackInfo ci) {
		Frame.blockChanged(pos);
	}

	@Inject(method = "onChunkLoaded", at = @At("HEAD"))
	private void damascium$chunkArrived(ChunkPos pos, CallbackInfo ci) {
		Frame.chunkArrived(pos);
	}

	@Inject(method = "renderLevel", at = @At("RETURN"))
	private void damascium$end(CallbackInfo ci) {
		Frame.end();
	}
}
