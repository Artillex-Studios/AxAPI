package com.artillexstudios.axapi.items.components.data;

import java.util.Collection;

public record TooltipDisplay(boolean splitLines, boolean hideTooltip, Collection<String> hiddenComponents) {

    public TooltipDisplay(boolean hideTooltip, Collection<String> hiddenComponents) {
        this(false, hideTooltip, hiddenComponents);
    }
}
