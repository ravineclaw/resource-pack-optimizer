package dev.ravineclaw.rpo.sodium.mixin;

import dev.ravineclaw.rpo.sodium.SodiumShape;

public class SodiumSwitchPlugin extends SodiumMixinPlugin {
	@Override
	public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
		return super.shouldApplyMixin(targetClassName, mixinClassName) && (!mixinClassName.contains(".v09.") || SodiumShape.problem() == null);
	}
}
