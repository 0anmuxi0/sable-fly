package dev.ryanhcode.sable.mixinterface.compatibility.create;

import net.minecraft.core.HolderLookup;

public interface StickerBlockEntityExtension {
    public void sable$removeConstraint();

    public void sable$tickConstraint();

    public void sable$saveToContraption(HolderLookup.Provider var1);
}

