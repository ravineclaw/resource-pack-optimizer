package dev.ravineclaw.rpo.mixin;

import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ravineclaw.rpo.FileIdentity;
import dev.ravineclaw.rpo.RpoSettings;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import net.minecraft.util.HttpUtil;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(HttpUtil.class)
public abstract class HttpUtilMixin {
	@WrapMethod(method = "hashFile")
	private static HashCode rpo$hashOnce(final Path file, final HashFunction hashFunction, final Operation<HashCode> original) {
		if (!RpoSettings.active()) {
			return original.call(file, hashFunction);
		}

		HashCode known = FileIdentity.knownHash(file, hashFunction);
		if (known != null) {
			return known;
		}

		BasicFileAttributes before = FileIdentity.attributes(file);
		HashCode hash = original.call(file, hashFunction);
		if (hash != null) {
			FileIdentity.hashed(file, before, hashFunction, hash);
		}

		return hash;
	}

	@WrapMethod(method = "updateModificationTime")
	private static void rpo$rememberAcrossTouch(final Path file, final Operation<Void> original) {
		FileIdentity.Verified before = FileIdentity.beforeTouch(file);
		original.call(file);
		if (before != null) {
			FileIdentity.touched(file, before);
		}
	}
}
