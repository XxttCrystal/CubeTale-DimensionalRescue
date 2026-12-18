package com.xxttcrystal.rescue.boot;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.earlydisplay.RenderElement;

public final class RescueEarlyWindow extends DisplayWindow {
    private final StartupCosmos cosmos = new StartupCosmos();
    private volatile boolean installed;
    private boolean captured;
    private final int[] gameWidth = new int[1], gameHeight = new int[1];

    @Override public void render(int alpha) {
        long handle = org.lwjgl.glfw.GLFW.glfwGetCurrentContext();
        if (handle != 0) org.lwjgl.glfw.GLFW.glfwGetFramebufferSize(handle, gameWidth, gameHeight);
        super.render(alpha);
    }

    @Override public String name() { return StartupBootstrapper.PROVIDER; }

    @Override public void updateModuleReads(ModuleLayer gameLayer) {
        var neoforge = gameLayer.findModule("neoforge").orElseThrow();
        RescueEarlyWindow.class.getModule().addReads(neoforge);
        var overlay = Class.forName(neoforge, "net.neoforged.neoforge.client.loading.NeoForgeLoadingOverlay");
        if (overlay == null) throw new IllegalStateException("Missing NeoForge loading overlay");
        try {
            var factory = overlay.getMethod("newInstance", Supplier.class, Supplier.class, Consumer.class, DisplayWindow.class);
            var field = DisplayWindow.class.getDeclaredField("loadingOverlay");
            field.setAccessible(true);
            field.set(this, factory);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot hand the early window to NeoForge", failure);
        }
    }

    @Override public Runnable start(String minecraftVersion, String loaderVersion) {
        Runnable tick = super.start(minecraftVersion, loaderVersion);
        try {
            var field = DisplayWindow.class.getDeclaredField("renderScheduler");
            field.setAccessible(true);
            var scheduler = (ScheduledExecutorService)field.get(this);
            scheduler.schedule(this::installScene, 2, TimeUnit.MILLISECONDS);
        } catch (ReflectiveOperationException failure) { warn(failure); }
        return tick;
    }

    @SuppressWarnings("unchecked")
    private void installScene() {
        try {
            var field = DisplayWindow.class.getDeclaredField("elements");
            field.setAccessible(true);
            var original = List.copyOf((List<RenderElement>)field.get(this));
            var surface = new BootSurface(this);
            var loader = RenderElement.class.getClassLoader();
            var initializer = Class.forName(RenderElement.class.getName()+"$Initializer", false, loader);
            var renderer = Class.forName(RenderElement.class.getName()+"$Renderer", false, loader);
            Object draw = Proxy.newProxyInstance(loader, new Class<?>[]{renderer}, (proxy, method, args) -> {
                if (installed) {
                    try {
                        surface.fit(gameWidth[0], gameHeight[0]);
                        cosmos.draw();
                        if (!captured && Boolean.getBoolean("cubetale.endMenuSmoke") && gameWidth[0] == 0) {
                            surface.capturePresented(); captured = true;
                        }
                        return null;
                    } catch (ReflectiveOperationException | RuntimeException failure) { installed = false; warn(failure); }
                }
                for (var element : original) element.render((RenderElement.DisplayContext)args[1], (int)args[2]);
                return null;
            });
            Object init = Proxy.newProxyInstance(loader, new Class<?>[]{initializer}, (proxy, method, args) -> draw);
            var element = RenderElement.class.getConstructor(initializer).newInstance(init);
            field.set(this, new ArrayList<>(List.of(element)));
            installed = true;
        } catch (ReflectiveOperationException | RuntimeException failure) { warn(failure); }
    }

    private static void warn(Exception failure) {
        System.getLogger("CubeTale/EarlyWindow").log(System.Logger.Level.WARNING, "Using NeoForge loading fallback", failure);
    }

    @Override public void addMojangTexture(int textureId) { if (!installed) super.addMojangTexture(textureId); }
    @Override public void close() { cosmos.close(); super.close(); }
}
