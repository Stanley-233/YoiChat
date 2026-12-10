package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.client.VoiceSettings;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class VoiceSettingsScreen extends OptionsSubScreen {
    private final VoiceClient client;
    private final KeyMapping talk;
    private Button binding;
    private boolean pickingKey;

    VoiceSettingsScreen(Screen parent, VoiceClient client, KeyMapping talk) {
        super(parent, Minecraft.getInstance().options, Component.translatable("yoichat.settings.title"));
        this.client = client;
        this.talk = talk;
    }

    @Override protected void addOptions() {
        var settings = client.settings();
        var microphone = CycleButton.onOffBuilder(settings.microphoneEnabled())
                .withTooltip(on -> Tooltip.create(Component.translatable("yoichat.settings.microphone_help")))
                .create(Component.translatable("yoichat.settings.microphone"),
                        (button, enabled) -> save(new VoiceSettings(enabled, client.settings().trigger())));
        list.addBig(microphone);
        var trigger = CycleButton.builder(VoiceSettingsScreen::triggerName, settings.trigger())
                .withValues(VoiceSettings.Trigger.values())
                .withTooltip(mode -> Tooltip.create(Component.translatable("yoichat.settings.trigger_help")))
                .create(Component.translatable("yoichat.settings.trigger"), (button, mode) -> {
                    save(new VoiceSettings(client.settings().microphoneEnabled(), mode));
                    binding.active = mode == VoiceSettings.Trigger.PUSH_TO_TALK;
                });
        list.addBig(trigger);
        binding = Button.builder(bindingLabel(), button -> {
            pickingKey = true;
            button.setMessage(bindingLabel());
        }).build();
        binding.active = settings.trigger() == VoiceSettings.Trigger.PUSH_TO_TALK;
        list.addBig(binding);
    }

    private static Component triggerName(VoiceSettings.Trigger mode) {
        return Component.translatable(mode == VoiceSettings.Trigger.AUTOMATIC
                ? "yoichat.settings.automatic" : "yoichat.settings.push_to_talk");
    }

    private void save(VoiceSettings settings) {
        if (!client.apply(settings)) list.addHeader(Component.translatable("yoichat.settings.save_failed"));
    }

    private Component bindingLabel() {
        return pickingKey ? Component.translatable("yoichat.settings.press_key")
                : Component.translatable("yoichat.settings.binding", talk.getTranslatedKeyMessage());
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!pickingKey) return super.keyPressed(event);
        if (!event.isEscape()) client.rebind(InputConstants.getKey(event));
        pickingKey = false;
        binding.setMessage(bindingLabel());
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!pickingKey) return super.mouseClicked(event, doubleClick);
        client.rebind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
        pickingKey = false;
        binding.setMessage(bindingLabel());
        return true;
    }
}
