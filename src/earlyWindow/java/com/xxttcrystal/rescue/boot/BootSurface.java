package com.xxttcrystal.rescue.boot;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.neoforged.fml.earlydisplay.ColourScheme;
import net.neoforged.fml.earlydisplay.DisplayWindow;
import net.neoforged.fml.earlydisplay.EarlyFramebuffer;
import net.neoforged.fml.earlydisplay.RenderElement.DisplayContext;
import static org.lwjgl.opengl.GL32C.*;

final class BootSurface {
    private final DisplayWindow window;
    private final Field framebuffer, context, width, height;
    private final Constructor<EarlyFramebuffer> create;
    private final Method activate, present;

    BootSurface(DisplayWindow window) throws ReflectiveOperationException {
        this.window = window;
        framebuffer = field("framebuffer"); context = field("context"); width = field("fbWidth"); height = field("fbHeight");
        create = EarlyFramebuffer.class.getDeclaredConstructor(DisplayContext.class); create.setAccessible(true);
        activate = EarlyFramebuffer.class.getDeclaredMethod("activate"); activate.setAccessible(true);
        present = EarlyFramebuffer.class.getDeclaredMethod("draw", int.class, int.class); present.setAccessible(true);
    }

    private static Field field(String name) throws ReflectiveOperationException {
        var field = DisplayWindow.class.getDeclaredField(name); field.setAccessible(true); return field;
    }

    void fit(int gameWidth, int gameHeight) throws ReflectiveOperationException {
        int pixelsWide = gameWidth > 0 ? gameWidth : width.getInt(window);
        int pixelsHigh = gameHeight > 0 ? gameHeight : height.getInt(window);
        var previous = window.context();
        if (pixelsWide <= 0 || pixelsHigh <= 0 || (previous.width() == pixelsWide && previous.height() == pixelsHigh
                && previous.scale() == 1 && previous.colourScheme() == ColourScheme.BLACK)) return;
        var resized = new DisplayContext(pixelsWide, pixelsHigh, 1, previous.elementShader(), ColourScheme.BLACK, previous.performance());
        var old = (EarlyFramebuffer)framebuffer.get(window);
        var target = create.newInstance(resized);
        framebuffer.set(window, target); context.set(window, resized);
        old.close(); activate.invoke(target);
        glViewport(0, 0, pixelsWide, pixelsHigh);
    }

    void capturePresented() throws ReflectiveOperationException {
        var size = window.context();
        var target = framebuffer.get(window);
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            present.invoke(target, size.width(), size.height());
            StartupCosmos.capture(size.width(), size.height());
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read); glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        }
    }
}
