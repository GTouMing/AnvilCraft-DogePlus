package dev.anvilcraft.gtouming.doge_plus.client.gui.widget;

import dev.anvilcraft.gtouming.doge_plus.client.gui.screen.MobileSilencerScreen;
import dev.dubhe.anvilcraft.constant.SharedTextures;
import lombok.Getter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class MobileSilencerButton extends Button {
        private final Identifier texture;
        @Getter
        private final int index;
        private final MobileSilencerScreen parent;
        private final int variant;

        /**
         * 主动静音器 screen 的按钮
         */
        public MobileSilencerButton(int x, int y, int index, int variant, OnPress onPress, MobileSilencerScreen parent, String textureVariant) {
            super(x, y, 10, 10, Component.literal(""), onPress, var -> parent.getSoundTextAt(index, variant).copy());
            this.height = 15;
            this.width = 112;
            this.index = index;
            this.texture = SharedTextures.textureGui("machine/active_silencer/button_%s".formatted(textureVariant));
            this.parent = parent;
            this.variant = variant;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor guiGraphics) {
            String searchText = this.parent.getFilterText();
            Identifier soundId = this.parent.getSoundIdAt(this.index, this.variant);
            if (soundId == null) return;
            this.renderTexture(guiGraphics, this.texture, this.getX(), this.getY(), 0, 0, 15, this.width, this.height, 112, 30);
            Component message;
            if (searchText.startsWith("#") || searchText.startsWith("~")) {
                message = this.parent.getSoundTextAt(this.index, this.variant);
            } else {
                message = highlighted(this.parent.getSoundTextAt(this.index, this.variant).getString(), searchText, ChatFormatting.WHITE, ChatFormatting.YELLOW);
            }
            this.setMessage(message);
            // 与前置 SilencerButton 一致：交给按钮自己的标签绘制，它按内容区居中 / 裁剪；
            // 直接 text(font, message, getX(), getY(), ...) 会贴在左上角且不换行。
            this.extractDefaultLabel(guiGraphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE));
            if (this.isHovered()) {
                Component soundIdText = highlighted(soundId.toString(), searchText.replaceFirst("#", ""), ChatFormatting.GRAY, ChatFormatting.YELLOW);
                guiGraphics.setTooltipForNextFrame(this.parent.getFont(),
                        List.of(message.getVisualOrderText(), soundIdText.getVisualOrderText()),
                        guiGraphics.mouseX(), guiGraphics.mouseY());
            }
        }

        private static Component highlighted(String original, String hightlighted, ChatFormatting originalFormatting, ChatFormatting highlightFormatting) {
            try {
                String[] parts = original.split(Pattern.quote(hightlighted), -1);
                List<Component> components = new ArrayList<>();
                for (String s : parts) {
                    components.add(Component.literal(s).copy().setStyle(Style.EMPTY.applyFormat(originalFormatting)));
                }
                return ComponentUtils.formatList(components, Component.literal(hightlighted).withStyle(highlightFormatting));
            } catch (Throwable e) {
                return Component.literal(original);
            }
        }

        public void renderTexture(GuiGraphicsExtractor guiGraphics, Identifier texture, int x, int y, int puOffset, int pvOffset, int textureDifference, int width, int height, int textureWidth, int textureHeight) {
            int i = pvOffset;
            if (this.isHovered()) {
                i += textureDifference;
            }
            guiGraphics.blit(GuiPipeline.TEXTURED,
                    texture, x, y, puOffset, i, width, height, textureWidth, textureHeight);
        }
}
