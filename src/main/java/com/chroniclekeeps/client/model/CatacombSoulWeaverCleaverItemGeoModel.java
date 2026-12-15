package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.CatacombSoulWeaverCleaverItem;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link CatacombSoulWeaverCleaverItem}.
 *
 * <p>Bypasses GeckoLib's same-frame {@code isReRender} cache for {@code GUI} / {@code FIXED}
 * icons so hotbar and item-frame renders stay crisp, centered, and completely isolated from
 * active F1/F5 swing or cast animations.</p>
 */
public class CatacombSoulWeaverCleaverItemGeoModel extends GeoModel<CatacombSoulWeaverCleaverItem> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/item/catacomb_soul_weaver_cleaver.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/item/catacomb_soul_weaver_cleaver.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/catacomb_soul_weaver_cleaver_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/item/catacomb_soul_weaver_cleaver.animation.json");

	private static final String[] ANIMATED_BONES = {"handle", "soul_core", "legs_left", "legs_right"};

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;

	public void setActiveDisplayContext(ItemDisplayContext ctx) {
		this.activeDisplayContext = ctx;
	}

	/** Captures rotation &amp; scale of animated bones before synchronous GUI/FIXED icon rendering. */
	public float[] captureAnimatedPose() {
		float[] state = new float[ANIMATED_BONES.length * 6];
		for (int i = 0; i < ANIMATED_BONES.length; i++) {
			GeoBone b = this.getAnimationProcessor().getBone(ANIMATED_BONES[i]);
			int base = i * 6;
			if (b != null) {
				state[base]     = b.getRotX();
				state[base + 1] = b.getRotY();
				state[base + 2] = b.getRotZ();
				state[base + 3] = b.getScaleX();
				state[base + 4] = b.getScaleY();
				state[base + 5] = b.getScaleZ();
			} else {
				state[base + 3] = 1.0f;
				state[base + 4] = 1.0f;
				state[base + 5] = 1.0f;
			}
		}
		return state;
	}

	public void restoreAnimatedPose(float[] state) {
		if (state == null || state.length < ANIMATED_BONES.length * 6) {
			return;
		}
		for (int i = 0; i < ANIMATED_BONES.length; i++) {
			GeoBone b = this.getAnimationProcessor().getBone(ANIMATED_BONES[i]);
			if (b != null) {
				int base = i * 6;
				b.setRotX(state[base]);
				b.setRotY(state[base + 1]);
				b.setRotZ(state[base + 2]);
				b.setScaleX(state[base + 3]);
				b.setScaleY(state[base + 4]);
				b.setScaleZ(state[base + 5]);
			}
		}
	}

	private void applyStaticIconPose() {
		for (String name : ANIMATED_BONES) {
			GeoBone b = this.getAnimationProcessor().getBone(name);
			if (b != null) {
				b.setRotX(0.0f);
				b.setRotY(0.0f);
				b.setRotZ(0.0f);
				b.setScaleX(1.0f);
				b.setScaleY(1.0f);
				b.setScaleZ(1.0f);
			}
		}
	}

	@Override
	public void handleAnimations(
		CatacombSoulWeaverCleaverItem animatable,
		long instanceId,
		AnimationState<CatacombSoulWeaverCleaverItem> animationState,
		float partialTick
	) {
		if (this.activeDisplayContext == ItemDisplayContext.GUI
			|| this.activeDisplayContext == ItemDisplayContext.FIXED) {
			this.applyStaticIconPose();
			return;
		}
		super.handleAnimations(animatable, instanceId, animationState, partialTick);
	}

	@Override
	public ResourceLocation getModelResource(CatacombSoulWeaverCleaverItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(CatacombSoulWeaverCleaverItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(CatacombSoulWeaverCleaverItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(CatacombSoulWeaverCleaverItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

