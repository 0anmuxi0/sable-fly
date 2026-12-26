package dev.ryanhcode.sable.mixinterface.compatibility.flywheel;

import com.zurrtum.create.client.flywheel.api.visualization.VisualizationContext;
import dev.ryanhcode.sable.mixinhelper.compatibility.flywheel.SubLevelEmbedding;
import dev.ryanhcode.sable.sublevel.SubLevel;

public interface BlockEntityStorageExtension {

    void sable$setPlanVisualizationContext(VisualizationContext visualizationContext);

    SubLevelEmbedding sable$getEmbeddingInfo(SubLevel subLevel);

    void sable$preFlywheelFrame();
}
