package com.novaclient.gui;

import com.novaclient.core.AccountStorage;
import com.novaclient.util.RenderUtil;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.multiplayer.ServerData;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.List;

/**
 * Lunar-style in-game Account Switcher GUI synced with NovaLauncher & Legacy accounts.
 */
public class GuiAccountManager extends GuiScreen {
    private final GuiScreen parentScreen;
    private GuiTextField addAccountField;
    private List<AccountStorage.AccountEntry> accounts;
    private boolean autoReconnectServer = true;
    private String notice = "";
    private int noticeColor = 0xFF4ADE80;

    private int scrollOffset = 0;
    private int maxScroll = 0;
    private long lastClickTime = 0L;
    private String lastClickUser = "";

    private int panelX, panelY, panelW, panelH;

    public GuiAccountManager(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        panelW = Math.min(460, width - 28);
        panelH = Math.min(310, height - 28);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;

        addAccountField = new GuiTextField(701, fontRendererObj, panelX + 14, panelY + 56, panelW - 134, 18);
        addAccountField.setMaxStringLength(16);
        addAccountField.setEnableBackgroundDrawing(false);
        addAccountField.setTextColor(0xFFF8FAFC);

        reloadList();
    }

    private void reloadList() {
        this.accounts = AccountStorage.listAccounts();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        RenderUtil.drawRoundedRect(panelX, panelY, panelW, panelH, 8.0f, 0xEE0F131C);
        RenderUtil.drawRoundedOutline(panelX, panelY, panelW, panelH, 8.0f, 1.2f, 0xFF28354D);

        // Header
        RenderUtil.drawRoundedRect(panelX, panelY, panelW, 42, 8.0f, 0xFF141A27);
        RenderUtil.drawSolidRect(panelX, panelY + 34, panelX + panelW, panelY + 42, 0xFF141A27);
        RenderUtil.drawSolidRect(panelX, panelY + 42, panelX + panelW, panelY + 43, 0xFF232E44);

        String activeUser = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "NovaPlayer";
        AccountPillButton.drawAvatarBadge(fontRendererObj, activeUser, panelX + 12, panelY + 9, 24);
        fontRendererObj.drawStringWithShadow("\u00a7b\u00a7l\u0110\u1ed4I T\u00c0I KHO\u1ea2N \u00a77(LUNAR SWITCHER)", panelX + 44, panelY + 9, 0xFFFFFFFF);
        fontRendererObj.drawString("\u0110ang d\u00f9ng: \u00a7a" + activeUser + " \u00a78| UUID: " + AccountStorage.computeOfflineUuid(activeUser).substring(0, 8), panelX + 44, panelY + 23, 0xFF94A3B8);

        // Back button top-right
        int backW = 68;
        int backX = panelX + panelW - backW - 10;
        int backY = panelY + 11;
        boolean hoverBack = RenderUtil.isHovered(mouseX, mouseY, backX, backY, backW, 20);
        RenderUtil.drawRoundedRect(backX, backY, backW, 20, 4.0f, hoverBack ? 0xFF334155 : 0xFF1E293B);
        RenderUtil.drawRoundedOutline(backX, backY, backW, 20, 4.0f, 1.0f, 0xFF334155);
        fontRendererObj.drawString("< Quay l\u1ea1i", backX + 9, backY + 6, 0xFFE2E8F0);

        // Add & Quick Switch Bar
        int barX = panelX + 12;
        int barY = panelY + 50;
        int inputW = panelW - 134;
        RenderUtil.drawRoundedRect(barX, barY, inputW, 22, 4.0f, 0xFF0C1018);
        RenderUtil.drawRoundedOutline(barX, barY, inputW, 22, 4.0f, 1.0f, addAccountField.isFocused() ? 0xFF38BDF8 : 0xFF2A364F);
        addAccountField.xPosition = barX + 6;
        addAccountField.yPosition = barY + 7;
        addAccountField.width = inputW - 12;
        addAccountField.drawTextBox();
        if (addAccountField.getText().isEmpty() && !addAccountField.isFocused()) {
            fontRendererObj.drawString("Nh\u1eadp t\u00ean m\u1edbi (A-Z, 0-9, _)...", barX + 6, barY + 7, 0xFF64748B);
        }

        int addBtnX = barX + inputW + 6;
        int addBtnW = 104;
        boolean hoverAdd = RenderUtil.isHovered(mouseX, mouseY, addBtnX, barY, addBtnW, 22);
        RenderUtil.drawRoundedRect(addBtnX, barY, addBtnW, 22, 4.0f, hoverAdd ? 0xFF0284C7 : 0xFF0369A1);
        String addLbl = "+ Th\u00eam & \u0110\u1ed5i";
        fontRendererObj.drawStringWithShadow(addLbl, addBtnX + (addBtnW - fontRendererObj.getStringWidth(addLbl)) / 2, barY + 7, 0xFFFFFFFF);

        // Reconnect status row when connected to a multiplayer server
        int extraTop = 0;
        ServerData curServer = (mc.theWorld != null && !mc.isIntegratedServerRunning()) ? mc.getCurrentServerData() : null;
        if (curServer != null) {
            extraTop = 22;
            int srvY = panelY + 78;
            RenderUtil.drawRoundedRect(panelX + 12, srvY, panelW - 24, 18, 4.0f, 0xFF131A29);
            String srvTxt = "\u0110ang \u1edf server: \u00a7e" + fontRendererObj.trimStringToWidth(curServer.serverIP, panelW - 210);
            fontRendererObj.drawString(srvTxt, panelX + 18, srvY + 5, 0xFFCBD5E1);

            String recLbl = autoReconnectServer ? "T\u1ef1 v\u00e0o l\u1ea1i server: \u00a7aB\u1eacT" : "T\u1ef1 v\u00e0o l\u1ea1i server: \u00a77T\u1eaeT";
            int recW = 132;
            int recX = panelX + panelW - 14 - recW;
            boolean hovRec = RenderUtil.isHovered(mouseX, mouseY, recX, srvY, recW, 18);
            RenderUtil.drawRoundedRect(recX, srvY, recW, 18, 3.0f, hovRec ? 0xFF1E293B : 0xFF0F172A);
            fontRendererObj.drawString(recLbl, recX + (recW - fontRendererObj.getStringWidth(recLbl)) / 2, srvY + 5, 0xFFFFFFFF);
        }

        // Scrollable account list
        int listX = panelX + 12;
        int listY = panelY + 78 + extraTop;
        int listW = panelW - 24;
        int listH = panelH - (listY - panelY) - 24;

        int rowH = 34;
        int step = 38;
        maxScroll = Math.max(0, accounts.size() * step - listH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        RenderUtil.enableScissor(listX, listY, listW, listH);
        int cy = listY - scrollOffset;
        for (AccountStorage.AccountEntry acc : accounts) {
            if (cy + rowH >= listY && cy <= listY + listH) {
                boolean hovRow = RenderUtil.isHovered(mouseX, mouseY, listX, cy, listW, rowH);
                int bg = acc.active ? 0xFF13253D : (hovRow ? 0xFF192234 : 0xFF131823);
                int border = acc.active ? 0xFF38BDF8 : (hovRow ? 0xFF334155 : 0xFF232D42);
                RenderUtil.drawRoundedRect(listX, cy, listW, rowH, 5.0f, bg);
                RenderUtil.drawRoundedOutline(listX, cy, listW, rowH, 5.0f, 1.0f, border);

                AccountPillButton.drawAvatarBadge(fontRendererObj, acc.username, listX + 8, cy + 7, 20);
                fontRendererObj.drawStringWithShadow(acc.username, listX + 35, cy + 7, acc.active ? 0xFF7DD3FC : 0xFFF8FAFC);
                String meta = acc.sourceLabel + "  \u2022  UUID: " + acc.uuid.substring(0, 8);
                fontRendererObj.drawString(meta, listX + 35, cy + 19, 0xFF64748B);

                int delW = 20;
                int delX = listX + listW - delW - 8;
                int btnY = cy + 7;
                if (!acc.active) {
                    boolean hovDel = RenderUtil.isHovered(mouseX, mouseY, delX, btnY, delW, 20);
                    RenderUtil.drawRoundedRect(delX, btnY, delW, 20, 4.0f, hovDel ? 0xFFDC2626 : 0xFF7F1D1D);
                    fontRendererObj.drawString("X", delX + 7, btnY + 6, 0xFFFFFFFF);
                }

                int actW = acc.active ? 76 : (curServer != null && autoReconnectServer ? 92 : 76);
                int actX = (acc.active ? listX + listW - actW - 8 : delX - actW - 6);
                boolean hovAct = !acc.active && RenderUtil.isHovered(mouseX, mouseY, actX, btnY, actW, 20);
                RenderUtil.drawRoundedRect(actX, btnY, actW, 20, 4.0f,
                    acc.active ? 0xFF15803D : (hovAct ? 0xFF0284C7 : 0xFF1E3A8A));
                String actLbl = acc.active ? "\u2713 \u0110ang d\u00f9ng" : (curServer != null && autoReconnectServer ? "\u0110\u1ed5i & V\u00e0o l\u1ea1i" : "\u0110\u1ed5i t\u00e0i kho\u1ea3n");
                fontRendererObj.drawString(actLbl, actX + (actW - fontRendererObj.getStringWidth(actLbl)) / 2, btnY + 6, 0xFFFFFFFF);
            }
            cy += step;
        }
        RenderUtil.disableScissor();

        // Footer hint / notice
        String footerText = notice.isEmpty()
            ? "\u00a77M\u1eb9o: Double-click \u0111\u1ec3 \u0111\u1ed5i nhanh \u2022 T\u1ef1 \u0111\u1ed3ng b\u1ed9 2 chi\u1ec1u v\u1edbi NovaLauncher & Legacy"
            : notice;
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(footerText, panelW - 24), panelX + 12, panelY + panelH - 16, notice.isEmpty() ? 0xFF94A3B8 : noticeColor);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        addAccountField.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) return;

        // Back button
        int backW = 68;
        int backX = panelX + panelW - backW - 10;
        int backY = panelY + 11;
        if (RenderUtil.isHovered(mouseX, mouseY, backX, backY, backW, 20)) {
            mc.displayGuiScreen(parentScreen);
            return;
        }

        // + Add & Switch button
        int barX = panelX + 12;
        int barY = panelY + 50;
        int inputW = panelW - 134;
        int addBtnX = barX + inputW + 6;
        if (RenderUtil.isHovered(mouseX, mouseY, addBtnX, barY, 104, 22)) {
            submitNewAccount();
            return;
        }

        ServerData curServer = (mc.theWorld != null && !mc.isIntegratedServerRunning()) ? mc.getCurrentServerData() : null;
        int extraTop = 0;
        if (curServer != null) {
            extraTop = 22;
            int srvY = panelY + 78;
            int recW = 132;
            int recX = panelX + panelW - 14 - recW;
            if (RenderUtil.isHovered(mouseX, mouseY, recX, srvY, recW, 18)) {
                autoReconnectServer = !autoReconnectServer;
                return;
            }
        }

        int listX = panelX + 12;
        int listY = panelY + 78 + extraTop;
        int listW = panelW - 24;
        int listH = panelH - (listY - panelY) - 24;
        if (!RenderUtil.isHovered(mouseX, mouseY, listX, listY, listW, listH)) return;

        int rowH = 34;
        int step = 38;
        int cy = listY - scrollOffset;
        for (AccountStorage.AccountEntry acc : accounts) {
            if (RenderUtil.isHovered(mouseX, mouseY, listX, cy, listW, rowH)) {
                int delW = 20;
                int delX = listX + listW - delW - 8;
                int btnY = cy + 7;
                if (!acc.active && RenderUtil.isHovered(mouseX, mouseY, delX, btnY, delW, 20)) {
                    AccountStorage.removeAccount(acc.username);
                    reloadList();
                    notice = "\u0110\u00e3 \u1ea9n t\u00e0i kho\u1ea3n " + acc.username;
                    noticeColor = 0xFFFBBF24;
                    return;
                }
                int actW = acc.active ? 76 : (curServer != null && autoReconnectServer ? 92 : 76);
                int actX = (acc.active ? listX + listW - actW - 8 : delX - actW - 6);
                if (!acc.active && RenderUtil.isHovered(mouseX, mouseY, actX, btnY, actW, 20)) {
                    performSwitch(acc.username);
                    return;
                }
                long now = System.currentTimeMillis();
                if (!acc.active && acc.username.equalsIgnoreCase(lastClickUser) && now - lastClickTime < 400L) {
                    performSwitch(acc.username);
                    return;
                }
                lastClickTime = now;
                lastClickUser = acc.username;
                return;
            }
            cy += step;
        }
    }

    private void submitNewAccount() {
        String clean = AccountStorage.sanitizeUsername(addAccountField.getText());
        if (clean.isEmpty()) {
            notice = "T\u00ean nh\u00e2n v\u1eadt kh\u00f4ng h\u1ee3p l\u1ec7 (ch\u1ec9 g\u1ed3m A-Z, 0-9, _).";
            noticeColor = 0xFFF87171;
            return;
        }
        addAccountField.setText("");
        performSwitch(clean);
    }

    private void performSwitch(String username) {
        ServerData curServer = (mc.theWorld != null && !mc.isIntegratedServerRunning()) ? mc.getCurrentServerData() : null;
        String switched = AccountStorage.switchSession(username, autoReconnectServer, null);
        if (switched == null) return;
        if (curServer != null && autoReconnectServer) {
            return; // GuiConnecting already opened
        }
        reloadList();
        notice = "\u0110\u00e3 chuy\u1ec3n sang t\u00e0i kho\u1ea3n: " + switched;
        noticeColor = 0xFF4ADE80;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parentScreen);
            return;
        }
        if ((keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) && addAccountField.isFocused()) {
            submitNewAccount();
            return;
        }
        if (addAccountField.textboxKeyTyped(typedChar, keyCode)) {
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            scrollOffset -= Integer.signum(wheel) * 24;
            scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
