package dev.deepdaddyttv.nullexpansion.client;

import dev.deepdaddyttv.nullexpansion.NullExpansion;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Keeps JEI's item list clear of the tabs, bars and panels beside the Nulls' screens. Loaded by JEI alone. */
@JeiPlugin
public final class JeiSupport implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return NullExpansion.id("jei");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(NullScreen.class, new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(NullScreen screen) {
                return screen.extraAreas();
            }
        });
    }
}
