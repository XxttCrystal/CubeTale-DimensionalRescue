package com.xxttcrystal.rescue.boot;

import java.awt.image.BufferedImage;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import org.lwjgl.system.MemoryUtil;
import static org.lwjgl.opengl.GL32C.*;

final class StartupCosmos {
    private final long start = System.nanoTime();
    private int program, vertexArray, mark, sizeLocation, timeLocation, progressLocation;
    private boolean still;
    private BufferedImage fallbackMark;
    private String lastLabel;
    private int lastWidth, lastHeight;
    private long nextLabelUpdate;
    private final int[] viewport = new int[4];

    void draw() {
        int previousProgram = glGetInteger(GL_CURRENT_PROGRAM), previousArray = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        int previousUnit = glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0);
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        boolean depth = glIsEnabled(GL_DEPTH_TEST), cull = glIsEnabled(GL_CULL_FACE);
        try {
            if (program == 0) initialize();
            glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE);
            glGetIntegerv(GL_VIEWPORT, viewport);
            glUseProgram(program); glBindVertexArray(vertexArray); glBindTexture(GL_TEXTURE_2D, mark);
            glUniform2f(sizeLocation, viewport[2], viewport[3]);
            glUniform1f(timeLocation, still ? 0 : (System.nanoTime()-start)*1e-9f);
            var meters = StartupNotificationManager.getCurrentProgress();
            float progress = -1;
            String detail = "初始化 NeoForge 启动窗口";
            for (var meter : meters) {
                if (meter.steps() > 0 && meter.current() >= meter.steps()) continue;
                progress = meter.steps() > 0 ? meter.progress() : -1;
                String label = meter.label() == null ? "" : meter.label().getText();
                detail = label == null || label.isBlank() || label.equals(meter.name()) ? meter.name() : meter.name() + " · " + label;
            }
            if (meters.isEmpty()) {
                var notices = StartupNotificationManager.getMessages();
                if (!notices.isEmpty()) detail = notices.getFirst().message().getText();
            }
            long now = System.nanoTime();
            if (lastWidth != viewport[2] || lastHeight != viewport[3] || (!detail.equals(lastLabel) && now >= nextLabelUpdate)) {
                updateLabel(viewport[2], viewport[3], detail);
                lastWidth = viewport[2]; lastHeight = viewport[3]; lastLabel = detail; nextLabelUpdate = now + 160_000_000L;
            }
            glUniform1f(progressLocation, progress);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        } finally {
            glUseProgram(previousProgram); glBindVertexArray(previousArray); glBindTexture(GL_TEXTURE_2D, previousTexture); glActiveTexture(previousUnit);
            if (depth) glEnable(GL_DEPTH_TEST);
            if (cull) glEnable(GL_CULL_FACE);
        }
    }

    private void initialize() {
        try (var source = StartupCosmos.class.getResourceAsStream("/end_cosmos.fsh"); var label = StartupCosmos.class.getResourceAsStream("/boot-mark.png")) {
            if (source == null || label == null) throw new IllegalStateException("Missing boot artwork");
            int vertex = compile(GL_VERTEX_SHADER, "#version 150\nvoid main(){vec2 corner=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(corner*2.-1.,0.,1.);}");
            int fragment = 0;
            try {
                fragment = compile(GL_FRAGMENT_SHADER, new String(source.readAllBytes(), StandardCharsets.UTF_8));
                program = glCreateProgram(); glAttachShader(program, vertex); glAttachShader(program, fragment); glLinkProgram(program);
            } finally {
                glDeleteShader(vertex);
                if (fragment != 0) glDeleteShader(fragment);
            }
            if (glGetProgrami(program, GL_LINK_STATUS)==GL_FALSE) throw new IllegalStateException(glGetProgramInfoLog(program));
            glUseProgram(program); glUniform1f(glGetUniformLocation(program,"NativeWindow"),1);
            glUniform1i(glGetUniformLocation(program,"Sampler0"),0);
            sizeLocation=glGetUniformLocation(program,"CanvasSize"); timeLocation=glGetUniformLocation(program,"Seconds"); progressLocation=glGetUniformLocation(program,"LoadProgress");
            vertexArray=glGenVertexArrays(); mark=glGenTextures(); glBindTexture(GL_TEXTURE_2D,mark);
            fallbackMark = ImageIO.read(label);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST); glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            var options=Path.of("options.txt");
            if (Files.isRegularFile(options)) still=Files.readAllLines(options, StandardCharsets.UTF_8).stream().anyMatch(line->line.matches("screenEffectScale:0(?:\\.0+)?"));
        } catch(IOException failure) { throw new IllegalStateException("Loading startup art",failure); }
    }

    private void updateLabel(int width, int height, String detail) {
        int unit = Math.clamp(Math.min(height / 37, width / 50), 12, 36);
        int span = Math.max(1, width * 79 / 100);
        var image = new BufferedImage(span, unit * 6, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setColor(Color.WHITE);
            var font = new Font("Microsoft YaHei", Font.PLAIN, unit);
            if (font.canDisplayUpTo("方块传说") != -1) font = new Font(Font.DIALOG, Font.PLAIN, unit);
            if (font.canDisplayUpTo("方块传说：超维救援") == -1) {
                graphics.setFont(font.deriveFont(Font.BOLD, unit * .8f));
                String series = "CUBE TALE  /  DIMENSIONAL RESCUE";
                graphics.drawString(series, (span - graphics.getFontMetrics().stringWidth(series)) / 2, unit);
                graphics.setFont(font.deriveFont(Font.BOLD, unit * 2.1f));
                String title = "方块传说：超维救援";
                graphics.drawString(title, (span - graphics.getFontMetrics().stringWidth(title)) / 2, unit * 4);
            } else graphics.drawImage(fallbackMark, (span - unit * 19) / 2, 0, unit * 19, unit * 4, null);
            graphics.setFont(font);
            String text = (font.canDisplayUpTo("正在加载") == -1 ? "正在加载：" : "Loading: ") + detail;
            var metrics = graphics.getFontMetrics();
            if (metrics.stringWidth(text) > span) {
                int end = text.length();
                while (end > 0 && metrics.stringWidth(text.substring(0, end) + "…") > span) end = text.offsetByCodePoints(end, -1);
                text = text.substring(0, end) + "…";
            }
            graphics.drawString(text, (span - metrics.stringWidth(text)) / 2, unit * 6 - metrics.getDescent());
        } finally { graphics.dispose(); }
        var pixels = ((java.awt.image.DataBufferInt)image.getRaster().getDataBuffer()).getData();
        int unpackBuffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int rowLength = glGetInteger(GL_UNPACK_ROW_LENGTH), alignment = glGetInteger(GL_UNPACK_ALIGNMENT);
        int skipRows = glGetInteger(GL_UNPACK_SKIP_ROWS), skipPixels = glGetInteger(GL_UNPACK_SKIP_PIXELS);
        int swapBytes = glGetInteger(GL_UNPACK_SWAP_BYTES);
        var bytes = MemoryUtil.memAlloc(pixels.length * 4);
        try {
            for (int pixel : pixels) bytes.putInt(pixel);
            bytes.flip();
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, 0); glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, 0); glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
            glPixelStorei(GL_UNPACK_SWAP_BYTES, GL_FALSE);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, span, image.getHeight(), 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, bytes);
        } finally {
            glPixelStorei(GL_UNPACK_ROW_LENGTH, rowLength); glPixelStorei(GL_UNPACK_ALIGNMENT, alignment);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, skipRows); glPixelStorei(GL_UNPACK_SKIP_PIXELS, skipPixels);
            glPixelStorei(GL_UNPACK_SWAP_BYTES, swapBytes);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
            MemoryUtil.memFree(bytes);
        }
    }

    private static int compile(int type,String source) {
        int shader=glCreateShader(type); glShaderSource(shader,source); glCompileShader(shader);
        if(glGetShaderi(shader,GL_COMPILE_STATUS)==GL_FALSE){String error=glGetShaderInfoLog(shader);glDeleteShader(shader);throw new IllegalStateException(error);}
        return shader;
    }

    static void capture(int width,int height) {
        var bytes=MemoryUtil.memAlloc(width*height*4);
        try {
            glReadPixels(0,0,width,height,GL_RGBA,GL_UNSIGNED_BYTE,bytes);
            BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
            for(int row=0;row<height;row++)for(int column=0;column<width;column++){
                int offset=(row*width+column)*4;
                image.setRGB(column,height-1-row,((bytes.get(offset)&255)<<16)|((bytes.get(offset+1)&255)<<8)|(bytes.get(offset+2)&255));
            }
            ImageIO.write(image,"png",Path.of("first-window.png").toFile());
        } catch(IOException failure){throw new IllegalStateException(failure);} finally {MemoryUtil.memFree(bytes);}
    }

    void close() {
        if(program!=0)glDeleteProgram(program);
        if(vertexArray!=0)glDeleteVertexArrays(vertexArray);
        if(mark!=0)glDeleteTextures(mark);
    }
}
