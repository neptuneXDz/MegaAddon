package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.systems.modules.Module;

public class NoTextureRotation extends Module {
    public NoTextureRotation() {
        super(AddonTemplate.CATEGORY, "no-texture-rotation", "Keeps block model random seeds fixed to reduce random texture rotations.");
    }
}
