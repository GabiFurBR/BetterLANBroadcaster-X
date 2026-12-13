package com.betterlanbroadcasterx.core.menu;

/**
 * Immutable result of handling a click, open, or text-input interaction in {@link ControlPanelController}.
 */
public record MenuInteractionResult(
        boolean allowed,
        boolean shouldClose,
        boolean requestsTextInput,
        String textInputPrompt,
        String feedbackMessage,
        MenuView updatedView
) {

    public static MenuInteractionResult denied(String feedbackMessage) {
        return new MenuInteractionResult(false, true, false, null, feedbackMessage, null);
    }

    public static MenuInteractionResult closed(String feedbackMessage) {
        return new MenuInteractionResult(true, true, false, null, feedbackMessage, null);
    }

    public static MenuInteractionResult rendered(MenuView view, String feedbackMessage) {
        return new MenuInteractionResult(true, false, false, null, feedbackMessage, view);
    }

    public static MenuInteractionResult textInput(String prompt, MenuView view) {
        return new MenuInteractionResult(true, false, true, prompt, prompt, view);
    }
}
