package dev.bs2mc.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

/** Alpha-weighted additive layers. Light must not write depth and mask later animation cells. */
final class CombatLight {
    private static final RenderPipeline LIGHT = pipeline("animation_light", Identifier.withDefaultNamespace("core/entity"));
    private static final RenderPipeline RIM = pipeline("combat_rim", Identifier.fromNamespaceAndPath("bs2mc", "core/combat_rim"));
    static final Function<Identifier, RenderType> animation = layer("bs2mc_animation_light", LIGHT);
    static final Function<Identifier, RenderType> rim = layer("bs2mc_combat_rim", RIM);

    private static RenderPipeline pipeline(String name, Identifier shader) {
        return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("bs2mc", "pipeline/" + name))
                .withVertexShader("core/entity").withFragmentShader(shader)
                .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
                .withSampler("Sampler0").withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
                .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).withCull(false).build();
    }

    private static Function<Identifier, RenderType> layer(String name, RenderPipeline pipeline) {
        return Util.memoize(texture -> RenderType.create(name, RenderSetup.builder(pipeline).withTexture("Sampler0", texture)
                .sortOnUpload().createRenderSetup()));
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterRenderPipelinesEvent event) -> {
            event.registerPipeline(LIGHT);
            event.registerPipeline(RIM);
        });
    }
}
