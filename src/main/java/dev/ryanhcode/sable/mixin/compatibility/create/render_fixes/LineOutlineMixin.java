package dev.ryanhcode.sable.mixin.compatibility.create.render_fixes;

import com.zurrtum.create.client.catnip.outliner.LineOutline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * 26.1.2: Create-Fly 仍走 legacy 渲染管线（render / renderInner，基于 VertexConsumer），
 * 26.3 才引入的 submit / submitInner 入口在这里不存在，先前从 26.3 搬来的
 * {@code diffPosTemp} 字段也从未存在于此版本（LineOutline 只有 start / end）。
 * 跨子关卡的轮廓投影由 legacy outline mixin（compatibility.create.*）负责，
 * 因此本类不再声明任何 shadow 或注入。保留注册是为了让插件按 modId 的门控保持一致，
 * 与 {@link dev.ryanhcode.sable.mixin.compatibility.create.LineOutlineMixin} 的做法相同。
 */
@Pseudo
@Mixin(value = {LineOutline.class})
public abstract class LineOutlineMixin {
}
