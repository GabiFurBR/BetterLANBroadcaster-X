package com.betterlanbroadcasterx.modded;

import com.betterlanbroadcasterx.core.config.BroadcastConfig;
import com.betterlanbroadcasterx.core.config.ConfigValidator;
import com.betterlanbroadcasterx.core.network.NetworkInterfaceDescriptor;
import com.betterlanbroadcasterx.core.platform.BlbxLogger;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Options of the worlds this player opens to LAN.
 *
 * <p>Only uses parts of Minecraft that are the same in every supported version, so it has no drawing code of its
 * own.</p>
 */
final class LanWorldScreen extends Screen {

    private static final int WIDTH = 300;
    private static final int MAX_TEXT_LENGTH = 256;
    // The color of this text in the Multiplayer screen.
    private static final int LIST_TEXT_COLOR = 0x808080;
    private static final String PLACEHOLDERS = "{player} {world} {online} {max} {version} &a &l";

    private final Screen parent;
    private final LanWorldAnnouncer announcer;
    private final UnaryOperator<String> preview;
    private final BlbxLogger logger;

    private boolean open = true;
    private boolean reading;
    private boolean saving;
    private Component problem;

    // Null until the file is read.
    private BroadcastConfig config;
    private List<NetworkInterfaceDescriptor> adapters = List.of();
    private boolean announce;
    private String text;
    private List<String> networks = List.of();
    private int network;

    /**
     * @param preview turns the typed text into what other players see
     */
    LanWorldScreen(Screen parent, LanWorldAnnouncer announcer, UnaryOperator<String> preview, BlbxLogger logger) {
        super(text("title"));
        this.parent = parent;
        this.announcer = announcer;
        this.preview = preview;
        this.logger = logger;
    }

    static MutableComponent text(String key, Object... arguments) {
        return Component.translatable("betterlanbroadcasterx.lan." + key, arguments);
    }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
        layout.addTitleHeader(title, font);

        LinearLayout content = layout.addToContents(LinearLayout.vertical().spacing(8));
        content.defaultCellSetting().alignHorizontallyCenter();
        if (config != null) {
            addOptions(layout, content);
        }
        if (problem != null) {
            content.addChild(new MultiLineTextWidget(problem.copy().withStyle(ChatFormatting.RED), font)
                    .setMaxWidth(WIDTH)
                    .setCentered(true));
        }

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        Button save = footer.addChild(
                Button.builder(Component.translatable("selectWorld.edit.save"), button -> save()).build());
        save.active = config != null && !saving;
        footer.addChild(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).build());

        layout.visitWidgets(this::addRenderableWidget);
        layout.arrangeElements();

        // Last, because the options may already be there, and showing them builds this screen again.
        if (!reading) {
            reading = true;
            announcer.readOptions().whenCompleteAsync(this::showOptions, minecraft);
        }
    }

    private void addOptions(HeaderAndFooterLayout layout, LinearLayout content) {
        content.addChild(Button.builder(announceLabel(), button -> {
            announce = !announce;
            button.setMessage(announceLabel());
        }).width(WIDTH).tooltip(Tooltip.create(text("announce.tooltip"))).build());

        LinearLayout textGroup = content.addChild(LinearLayout.vertical().spacing(4));
        textGroup.defaultCellSetting().alignHorizontallyCenter();
        textGroup.addChild(line(text("text")));
        EditBox field = textGroup.addChild(new EditBox(font, WIDTH, 20, text("text")));
        textGroup.addChild(line(text("placeholders", PLACEHOLDERS).withStyle(ChatFormatting.GRAY)));
        StringWidget previewLine = textGroup.addChild(line(previewLabel()));
        field.setMaxLength(Math.max(MAX_TEXT_LENGTH, text.length()));
        field.setHint(Component.literal(LanWorldText.DEFAULT).withStyle(ChatFormatting.DARK_GRAY));
        field.setValue(text);
        field.setResponder(typed -> {
            text = typed;
            previewLine.setMessage(previewLabel());
            layout.arrangeElements();
        });

        content.addChild(Button.builder(networkLabel(), button -> {
            network = (network + 1) % networks.size();
            button.setMessage(networkLabel());
        }).width(WIDTH).tooltip(Tooltip.create(text("network.tooltip"))).build());
    }

    private void showOptions(LanWorldAnnouncer.Options options, Throwable error) {
        if (error != null) {
            logger.error("The LAN world options could not be read.", error);
            problem = text("read_failed", LanWorldAnnouncer.CONFIG_FILE);
        } else {
            config = options.config();
            adapters = options.adapters();
            announce = config.broadcastEnabled();
            text = config.motd();

            String saved = config.isAutoInterface() ? ConfigValidator.AUTO_VALUE : config.networkInterface();
            networks = new ArrayList<>(List.of(ConfigValidator.AUTO_VALUE));
            for (NetworkInterfaceDescriptor adapter : adapters) {
                networks.add(adapter.matchesSelector(saved) ? saved : adapter.displayName());
            }
            if (!networks.contains(saved)) {
                networks.add(saved);
            }
            network = networks.indexOf(saved);
        }
        if (open) {
            rebuildWidgets();
        }
    }

    private void save() {
        BroadcastConfig changed = config.toBuilder()
                .broadcastEnabled(announce)
                .motd(textOrDefault())
                .networkInterface(networks.get(network))
                .build();
        saving = true;
        problem = null;
        rebuildWidgets();
        announcer.save(changed).whenCompleteAsync((ignored, error) -> finishSaving(error), minecraft);
    }

    private void finishSaving(Throwable error) {
        saving = false;
        if (error != null) {
            logger.error("The LAN world options could not be saved.", error);
            problem = text("save_failed");
        }
        if (!open) {
            return;
        }
        if (error == null) {
            onClose();
        } else {
            rebuildWidgets();
        }
    }

    @Override
    public void onClose() {
        LanWorldClient.show(parent);
    }

    @Override
    public void removed() {
        super.removed();
        open = false;
    }

    private StringWidget line(Component message) {
        return new StringWidget(message, font).setMaxWidth(WIDTH, StringWidget.TextOverflow.SCROLLING);
    }

    private Component announceLabel() {
        return CommonComponents.optionStatus(text("announce"), announce);
    }

    private Component previewLabel() {
        return text("preview", Component.literal(preview.apply(textOrDefault())).withColor(LIST_TEXT_COLOR));
    }

    private String textOrDefault() {
        return text.isBlank() ? LanWorldText.DEFAULT : text;
    }

    private Component networkLabel() {
        String selected = networks.get(network);
        Component name = text("network.missing", selected);
        if (selected.equals(ConfigValidator.AUTO_VALUE)) {
            name = text("network.auto");
        } else {
            for (NetworkInterfaceDescriptor adapter : adapters) {
                if (adapter.matchesSelector(selected)) {
                    name = Component.literal(adapter.displayName());
                    break;
                }
            }
        }
        return CommonComponents.optionNameValue(text("network"), name);
    }
}
