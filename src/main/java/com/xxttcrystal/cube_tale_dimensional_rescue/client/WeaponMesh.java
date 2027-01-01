package com.xxttcrystal.cube_tale_dimensional_rescue.client;

import com.xxttcrystal.cube_tale_dimensional_rescue.DimensionalRescue;
import java.io.IOException;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Fang and Eclipse use the same big-endian triangle stream, XYZ / UV / normal per vertex. */
final class WeaponMesh {
    private final float[] data;
    private final ResourceLocation texture;
    private final RenderType solid;

    WeaponMesh(String path) {
        texture = DimensionalRescue.id("textures/" + path + ".png");
        solid = RenderType.entityCutoutNoCull(texture);
        data = load(path);
    }

    private static float[] load(String path) {
        try (var in = WeaponMesh.class.getResourceAsStream("/assets/" + DimensionalRescue.MOD_ID + "/" + path + ".bin")) {
            if (in == null) throw new IOException("Missing weapon mesh");
            byte[] bytes = in.readAllBytes();
            if (bytes.length == 0 || bytes.length % 96 != 0) throw new IOException("Invalid weapon triangle stream");
            float[] data = new float[bytes.length / Float.BYTES];
            ByteBuffer.wrap(bytes).asFloatBuffer().get(data);
            return data;
        } catch (IOException ex) {
            com.mojang.logging.LogUtils.getLogger().error("Unavailable weapon mesh {}, using item sprite", path, ex);
            return new float[0];
        }
    }

    boolean draw(ItemStack item, Matrix4f pose, MultiBufferSource out, int light, int overlay, int alpha) {
        if (data.length == 0) return false;
        var vc = alpha == 255 ? ItemRenderer.getFoilBufferDirect(out, solid, true, item.hasFoil())
                : out.getBuffer(NeoForgeRenderTypes.getItemLayeredTranslucent(texture));
        int color = (alpha << 24) | 0xFFFFFF;
        Matrix3f normalMatrix = new Matrix3f(pose).invert().transpose();
        Vector3f pos = new Vector3f(), normal = new Vector3f();
        for (int i = 0; i < data.length; i += 24) {
            normal.set(data[i+5], data[i+6], data[i+7]).mul(normalMatrix).normalize();
            // Vanilla's item buffer uses quads. Repeat the last vertex for each triangle.
            for (int j = 0; j < 4; j++) {
                int k = i + Math.min(j, 2) * 8;
                if (j != 3) pos.set(data[k], data[k+1], data[k+2]).mulPosition(pose);
                vc.addVertex(pos.x, pos.y, pos.z, color, data[k+3], data[k+4], overlay, light, normal.x, normal.y, normal.z);
            }
        }
        return true;
    }
}
