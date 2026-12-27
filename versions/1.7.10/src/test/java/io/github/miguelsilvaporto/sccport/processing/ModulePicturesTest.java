package io.github.miguelsilvaporto.sccport.processing;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class ModulePicturesTest {

    @Test
    void everyModuleHasItsOwnPicture() {
        for (ProcessingModuleItem item : ProcessingModules.all()) {
            String path = "/assets/scc_unofficial/textures/items/" + item.moduleId() + ".png";
            assertNotNull(getClass().getResource(path), path);
        }
    }
}
