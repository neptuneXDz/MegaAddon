package com.example.addon.uiutils;

import com.example.addon.modules.UiUtils;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;

/** Form for constructing a container slot-click or button-click packet. */
public class UiUtilsFabricateScreen extends WindowScreen {
    private boolean slotClick = true;
    private ContainerInput input = ContainerInput.PICKUP;
    private WTextBox syncId, revision, slot, button;

    public UiUtilsFabricateScreen(GuiTheme theme) {
        super(theme, "Fabricate packet");
    }

    @Override
    public void initWidgets() {
        AbstractContainerMenu menu = MeteorClient.mc.player.containerMenu;
        WButton kind = add(theme.button("Packet: Slot click")).expandX().widget();
        kind.action = () -> {
            slotClick = !slotClick;
            kind.set(slotClick ? "Packet: Slot click" : "Packet: Button click");
        };

        syncId = field("Sync ID", menu.containerId);
        revision = field("Revision", menu.getStateId());
        slot = field("Slot", 0);
        button = field("Button", 0);

        WButton action = add(theme.button("Input: " + input.name())).expandX().widget();
        action.action = () -> {
            ContainerInput[] values = ContainerInput.values();
            input = values[(input.ordinal() + 1) % values.length];
            action.set("Input: " + input.name());
        };

        WHorizontalList row = add(theme.horizontalList()).expandX().widget();
        row.add(theme.button("Send")).expandX().widget().action = () -> transmit(false);
        row.add(theme.button("Queue")).expandX().widget().action = () -> transmit(true);
    }

    private WTextBox field(String label, int initial) {
        WHorizontalList row = add(theme.horizontalList()).expandX().widget();
        row.add(theme.label(label));
        return row.add(theme.textBox(Integer.toString(initial),
            (text, character) -> Character.isDigit(character) || character == '-')).expandX().widget();
    }

    private static int parse(WTextBox field) {
        try {
            return Integer.parseInt(field.get().trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private void transmit(boolean queue) {
        if (MeteorClient.mc.player == null || MeteorClient.mc.getConnection() == null || UiUtils.INSTANCE == null) return;
        Packet<?> packet;
        if (slotClick) {
            AbstractContainerMenu menu = MeteorClient.mc.player.containerMenu;
            packet = new ServerboundContainerClickPacket(
                parse(syncId), parse(revision), (short) parse(slot), (byte) parse(button),
                input, new Int2ObjectArrayMap<>(),
                HashedStack.create(menu.getCarried(), MeteorClient.mc.getConnection().decoratedHashOpsGenenerator())
            );
        } else {
            packet = new ServerboundContainerButtonClickPacket(parse(syncId), parse(button));
        }
        if (queue) UiUtils.INSTANCE.enqueue(packet);
        else UiUtils.INSTANCE.sendRaw(packet);
    }
}
