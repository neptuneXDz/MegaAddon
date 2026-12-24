package com.example.addon.uiutils;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import net.minecraft.world.item.ItemStack;
import com.example.addon.modules.UiUtils;

/** Small form for constructing a container action packet. */
public class UiUtilsFabricateScreen extends WindowScreen {
    private boolean slotClick = true;
    private ClickType clickType = ClickType.PICKUP;
    private WTextBox syncId, revision, slot, button;

    public UiUtilsFabricateScreen(GuiTheme theme) {
        super(theme, "Fabricate packet");
    }

    @Override
    public void initWidgets() {
        AbstractContainerMenu menu = MeteorClient.mc.player.containerMenu;
        WButton packetKind = add(theme.button("Packet: Slot click")).expandX().widget();
        packetKind.action = () -> {
            slotClick = !slotClick;
            packetKind.set(slotClick ? "Packet: Slot click" : "Packet: Button click");
        };

        syncId = field("Sync ID", menu.containerId);
        revision = field("Revision", menu.getStateId());
        slot = field("Slot", 0);
        button = field("Button", 0);

        WButton action = add(theme.button("Click action: " + clickType.name())).expandX().widget();
        action.action = () -> {
            ClickType[] values = ClickType.values();
            clickType = values[(clickType.ordinal() + 1) % values.length];
            action.set("Click action: " + clickType.name());
        };

        WHorizontalList row = add(theme.horizontalList()).expandX().widget();
        row.add(theme.button("Send")).expandX().widget().action = () -> send(false);
        row.add(theme.button("Queue")).expandX().widget().action = () -> send(true);
    }

    private WTextBox field(String name, int value) {
        WHorizontalList row = add(theme.horizontalList()).expandX().widget();
        row.add(theme.label(name));
        return row.add(theme.textBox(Integer.toString(value),
            (text, character) -> Character.isDigit(character) || character == '-')).expandX().widget();
    }

    private static int number(WTextBox box) {
        try {
            return Integer.parseInt(box.get().trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void send(boolean queue) {
        if (MeteorClient.mc.player == null || MeteorClient.mc.getConnection() == null || UiUtils.INSTANCE == null) return;
        Packet<?> packet;
        if (slotClick) {
            packet = new ServerboundContainerClickPacket(
                number(syncId), number(revision), (short) number(slot), (byte) number(button),
                clickType, new Int2ObjectArrayMap<>(), ItemStack.EMPTY
            );
        } else {
            packet = new ServerboundContainerButtonClickPacket(number(syncId), number(button));
        }
        if (queue) UiUtils.INSTANCE.enqueue(packet);
        else UiUtils.INSTANCE.sendRaw(packet);
    }
}
