package com.pride.workshop;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import nl.melonstudios.create.gui.style.CreateGui;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.Collections;

/**
 * Punch Card editor in Create's screen style: a brass-framed card with 8 x 8 hole positions (click / drag to punch or
 * fill), the card's name, and Create's widget buttons (confirm, invert, clear). The preview row shows the rug it
 * weaves in white on black.
 */
public class CardScreen extends GuiScreen {
    static final ResourceLocation BG = new ResourceLocation(Workshop.MODID, "textures/gui/punch_card.png");
    static final int W = 200, H = 168, CELL = 13, GX = 20, GY = 34;
    final EnumHand hand;
    long pattern;
    GuiTextField name;
    int left, top;
    /** drag: punch (1) or fill (0) while the mouse is held, -1 = not dragging */
    int paint = -1;

    CardScreen(EnumHand hand) {
        this.hand = hand;
        ItemStack st = net.minecraft.client.Minecraft.getMinecraft().player.getHeldItem(hand);
        this.pattern = Loom.Card.pattern(st);
        this.initName = st.hasTagCompound() ? st.getTagCompound().getString("Name") : "";
    }

    final String initName;

    @Override
    public void initGui() {
        this.left = (this.width - W) / 2; this.top = (this.height - H) / 2;
        Keyboard.enableRepeatEvents(true);
        this.name = new GuiTextField(0, this.fontRenderer, this.left + 22, this.top + 13, 100, 10);
        this.name.setEnableBackgroundDrawing(false);
        this.name.setMaxStringLength(32);
        this.name.setTextColor(0xFFFFEE);
        this.name.setText(this.initName);
    }

    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); this.send(); }
    @Override public boolean doesGuiPauseGame() { return false; }

    void send() { Workshop.NET.sendToServer(new Loom.CardMsg(this.pattern, this.name.getText(), this.hand == EnumHand.OFF_HAND ? 1 : 0)); }

    int cell(int mx, int my) {
        int c = (mx - this.left - GX) / CELL, r = (my - this.top - GY) / CELL;
        if (mx < this.left + GX || my < this.top + GY || c > 7 || r > 7) return -1;
        return r * 8 + c;
    }

    boolean hole(int i) { return (this.pattern >>> i & 1) != 0; }
    void set(int i, boolean v) { if (v) this.pattern |= 1L << i; else this.pattern &= ~(1L << i); }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        GlStateManager.color(1, 1, 1, 1);
        this.mc.getTextureManager().bindTexture(BG);
        this.drawTexturedModalRect(this.left, this.top, 0, 0, W, H);
        // holes: punched = dark hole with a brass ring shadow; blank = faint printed circle
        for (int i = 0; i < 64; i++) {
            int x = this.left + GX + (i % 8) * CELL, y = this.top + GY + (i / 8) * CELL;
            this.drawTexturedModalRect(x, y, this.hole(i) ? 213 : 200, 0, CELL, CELL);
        }
        // woven preview: the rug as the loom will make it
        int px = this.left + 132, py = this.top + 46;
        for (int i = 0; i < 64; i++) drawRect(px + (i % 8) * 7, py + (i / 8) * 7, px + (i % 8) * 7 + 7, py + (i / 8) * 7 + 7, this.hole(i) ? 0xFF1E1B18 : 0xFFF0EDE4);
        this.fontRenderer.drawString("Weaves", px + 6, py - 11, CreateGui.TITLE_GREY);
        this.name.drawTextBox();
        // Create widget buttons: confirm, invert, clear
        int bx = this.left + W - 30, by = this.top + H - 28;
        String[] tips = {"Done", "Invert", "Clear"};
        int[] icons = {CreateGui.I_CONFIRM, CreateGui.I_DOWN, CreateGui.I_TRASH};
        for (int b = 0; b < 3; b++) {
            int x = bx - b * 22;
            boolean hover = mx >= x && mx < x + 18 && my >= by && my < by + 18;
            CreateGui.button(hover ? 1 : 0, x, by);
            CreateGui.icon(icons[b], x + 1, by + 1);
            if (hover) CreateGui.tooltip(this, Collections.singletonList(tips[b]), mx, my);
        }
        this.fontRenderer.drawString(Long.bitCount(this.pattern) + " holes", this.left + 132, this.top + 112, CreateGui.TITLE_GREY);
        super.drawScreen(mx, my, pt);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        super.mouseClicked(mx, my, button);
        this.name.mouseClicked(mx, my, button);
        int i = this.cell(mx, my);
        if (i >= 0) { this.paint = this.hole(i) ? 0 : 1; this.set(i, this.paint == 1); this.click(); return; }
        int bx = this.left + W - 30, by = this.top + H - 28;
        for (int b = 0; b < 3; b++) {
            int x = bx - b * 22;
            if (mx < x || mx >= x + 18 || my < by || my >= by + 18) continue;
            this.click();
            if (b == 0) this.mc.displayGuiScreen(null);
            else if (b == 1) this.pattern = ~this.pattern;
            else this.pattern = 0;
        }
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long t) {
        int i = this.cell(mx, my);
        if (i >= 0 && this.paint >= 0 && this.hole(i) != (this.paint == 1)) { this.set(i, this.paint == 1); this.click(); }
    }

    @Override protected void mouseReleased(int mx, int my, int state) { this.paint = -1; }

    void click() { this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.6F)); }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (this.name.textboxKeyTyped(c, key)) return;
        super.keyTyped(c, key);
    }
}
