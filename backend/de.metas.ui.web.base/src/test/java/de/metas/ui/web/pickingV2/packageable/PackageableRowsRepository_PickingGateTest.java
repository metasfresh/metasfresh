package de.metas.ui.web.pickingV2.packageable;

import de.metas.ui.web.document.filter.DocumentFilterList;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Desktop picking (picking V2) offers what a picker may pick: its query leaves out what a picking gate holds back.
 */
public class PackageableRowsRepository_PickingGateTest
{
	@Test
	public void desktopPickingQuery_asksForOnlyWhatIsReleasedForPicking()
	{
		assertThat(PackageableRowsRepository.createPackageableQuery(DocumentFilterList.EMPTY, null).isOnlyReleasedForPicking()).isTrue();
	}
}
