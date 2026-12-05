package hellfirepvp.astralsorcery.common.data.journal;

import hellfirepvp.astralsorcery.client.screen.journal.page.RenderPageStructure;
import hellfirepvp.astralsorcery.common.data.research.ResearchNode;
import hellfirepvp.astralsorcery.common.lib.structure.PatternBlockArray;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * Journal page that displays a structure schematic via the 3D isometric renderer.
 */
public class JournalPageStructure implements JournalPage {

    private final PatternBlockArray structure;

    public JournalPageStructure(PatternBlockArray structure) {
        this.structure = structure;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public RenderablePage buildRenderPage(ResearchNode node, int nodePage) {
        return new RenderPageStructure(structure.getContents());
    }
}
