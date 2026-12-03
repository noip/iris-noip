package net.irisshaders.iris.gui.screen;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;

/**
 * Captures a clean GPU-side snapshot of the rendered 3D world (right after renderLevel, before any GUI)
 * so {@link ShaderPackScreen} can offer an instant Before/After comparison overlay across shader reloads.
 */
public final class ShaderComparisonSnapshot {
	public static final ShaderComparisonSnapshot INSTANCE = new ShaderComparisonSnapshot();

	private @Nullable GpuTexture snapshotTexture;
	private @Nullable GpuTextureView snapshotView;
	private int width;
	private int height;
	private @Nullable GpuFormat format;
	private boolean captureRequested;
	private @Nullable Runnable onCaptured;

	private ShaderComparisonSnapshot() {
	}

	public void requestCapture(@Nullable Runnable onCaptured) {
		this.captureRequested = true;
		this.onCaptured = onCaptured;
	}

	public void cancelPendingCapture() {
		this.captureRequested = false;
		this.onCaptured = null;
	}

	public boolean hasSnapshot() {
		return this.snapshotView != null && this.snapshotTexture != null && !this.snapshotTexture.isClosed();
	}

	public void onWorldRenderComplete(Minecraft minecraft) {
		if (!this.captureRequested) {
			return;
		}

		this.captureRequested = false;
		Runnable callback = this.onCaptured;
		this.onCaptured = null;

		if (minecraft.level == null) {
			return;
		}

		RenderTarget main = minecraft.gameRenderer.mainRenderTarget();
		if (main == null) {
			return;
		}

		GpuTexture src = main.getColorTexture();
		if (src == null || src.isClosed()) {
			return;
		}

		int w = src.getWidth(0);
		int h = src.getHeight(0);
		GpuFormat fmt = src.getFormat();
		if (w <= 0 || h <= 0 || fmt == null) {
			return;
		}

		GpuDevice device = RenderSystem.getDevice();
		if (this.snapshotTexture == null || this.snapshotTexture.isClosed() || this.width != w || this.height != h || this.format != fmt) {
			closeTextures();
			this.snapshotTexture = device.createTexture("Iris Before Snapshot",
				GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, fmt, w, h, 1, 1);
			this.snapshotView = device.createTextureView(this.snapshotTexture);
			this.width = w;
			this.height = h;
			this.format = fmt;
		}

		device.createCommandEncoder().copyTextureToTexture(src, this.snapshotTexture, 0, 0, 0, 0, 0, w, h);

		if (callback != null) {
			callback.run();
		}
	}

	public void blitFullscreen(GuiGraphicsExtractor guiGraphics, int screenWidth, int screenHeight) {
		if (!hasSnapshot()) {
			return;
		}

		guiGraphics.blit(this.snapshotView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
			0, 0, screenWidth, screenHeight, 0.0f, 1.0f, 1.0f, 0.0f);
	}

	public void clear() {
		cancelPendingCapture();
		closeTextures();
	}

	private void closeTextures() {
		if (this.snapshotView != null) {
			this.snapshotView.close();
			this.snapshotView = null;
		}
		if (this.snapshotTexture != null) {
			this.snapshotTexture.close();
			this.snapshotTexture = null;
		}
		this.width = 0;
		this.height = 0;
		this.format = null;
	}
}
