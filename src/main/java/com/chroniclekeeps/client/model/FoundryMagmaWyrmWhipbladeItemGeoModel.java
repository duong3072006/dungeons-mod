package com.chroniclekeeps.client.model;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.item.FoundryMagmaWyrmWhipbladeItem;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Client-only GeckoLib 4 {@link GeoModel} for {@link FoundryMagmaWyrmWhipbladeItem}.
 *
 * <p>Bypasses GeckoLib's same-frame {@code isReRender} cache for {@code GUI} / {@code FIXED}
 * renders so hotbar and item-frame icons stay crisp, retracted, and completely isolated from
 * active F1/F5 whip-extension animations.</p>
 */
public class FoundryMagmaWyrmWhipbladeItemGeoModel extends GeoModel<FoundryMagmaWyrmWhipbladeItem> {
	public static final ResourceLocation MODEL_LOCATION =
		ChronicleKeepsMod.id("geo/item/foundry_magma_wyrm_whipblade.geo.json");
	public static final ResourceLocation TEXTURE_LOCATION =
		ChronicleKeepsMod.id("textures/item/foundry_magma_wyrm_whipblade.png");
	public static final ResourceLocation EMISSIVE_TEXTURE =
		ChronicleKeepsMod.id("textures/item/foundry_magma_wyrm_whipblade_glowmask.png");
	public static final ResourceLocation ANIMATION_LOCATION =
		ChronicleKeepsMod.id("animations/item/foundry_magma_wyrm_whipblade.animation.json");

	private static final String[] ANIMATED_BONES = {
		"handle", "seg_1", "seg_2", "seg_3", "seg_4", "seg_5", "seg_6", "blade_tip"
	};

	private ItemDisplayContext activeDisplayContext = ItemDisplayContext.GUI;

	public void setActiveDisplayContext(ItemDisplayContext ctx) {
		this.activeDisplayContext = ctx;
	}

	/** Captures position &amp; rotation of all segmented whip bones before synchronous GUI/FIXED renders. */
	public float[] captureAnimatedPose() {
		float[] state = new float[ANIMATED_BONES.length * 6];
		for (int i = 0; i < ANIMATED_BONES.length; i++) {
			GeoBone b = this.getAnimationProcessor().getBone(ANIMATED_BONES[i]);
			int base = i * 6;
			if (b != null) {
				state[base]     = b.getRotX();
				state[base + 1] = b.getRotY();
				state[base + 2] = b.getRotZ();
				state[base + 3] = b.getPosX();
				state[base + 4] = b.getPosY();
				state[base + 5] = b.getPosZ();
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
				b.setPosX(state[base + 3]);
				b.setPosY(state[base + 4]);
				b.setPosZ(state[base + 5]);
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
				b.setPosX(0.0f);
				b.setPosY(0.0f);
				b.setPosZ(0.0f);
			}
		}
	}

	@Override
	public void handleAnimations(
		FoundryMagmaWyrmWhipbladeItem animatable,
		long instanceId,
		AnimationState<FoundryMagmaWyrmWhipbladeItem> animationState,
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
	public ResourceLocation getModelResource(FoundryMagmaWyrmWhipbladeItem animatable) {
		return MODEL_LOCATION;
	}

	@Override
	public ResourceLocation getTextureResource(FoundryMagmaWyrmWhipbladeItem animatable) {
		return TEXTURE_LOCATION;
	}

	@Override
	public ResourceLocation getAnimationResource(FoundryMagmaWyrmWhipbladeItem animatable) {
		return ANIMATION_LOCATION;
	}

	@Override
	public RenderType getRenderType(FoundryMagmaWyrmWhipbladeItem animatable, ResourceLocation texture) {
		return RenderType.entityCutoutNoCull(texture);
	}
}

