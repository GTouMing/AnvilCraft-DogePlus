package dev.anvilcraft.gtouming.doge_plus.api.entity;

/**
 * 物品实体渲染状态上「已被 Doge 节点捕获」标记的读写接口。
 *
 * <p>26.1 的实体渲染分成 extract/submit 两阶段：{@code submit} 只拿到渲染状态、
 * 拿不到实体，因此需要在 {@code extractRenderState}（能取到实体）时把捕获状态记到
 * 渲染状态上，供 {@code submit} 判断是否跳过绘制。</p>
 *
 * <p>实现由 {@code ItemEntityRenderStateMixin} 提供。</p>
 */
public interface ICapturedRenderState {

    void doge_plus$setCaptured(boolean captured);

    boolean doge_plus$isCaptured();
}
