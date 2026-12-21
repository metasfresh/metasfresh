package de.metas.archive.process;

import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The "Download PDF" settings are overridable per client only (ConfigurationLevel C): an org-level row is never read.
 */
class DownloadOutboundPdfsServiceTest
{
	private static final String SYSCONFIG_MaxSelectionSize = "de.metas.archive.download.MaxSelectionSize";
	private static final ClientId CLIENT = ClientId.ofRepoId(1000000);
	private static final OrgId ORG = OrgId.ofRepoId(1000001);

	private ISysConfigBL sysConfigBL;
	private DownloadOutboundPdfsService service;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		sysConfigBL = Services.get(ISysConfigBL.class);
		service = new DownloadOutboundPdfsService(ArchiveFileNameService.newInstanceForUnitTesting());
	}

	@Test
	void getMaxSelectionSize_noOverride_returnsDefault()
	{
		assertThat(service.getMaxSelectionSize(CLIENT)).isEqualTo(500);
	}

	@Test
	void getMaxSelectionSize_clientOverride_isUsed()
	{
		sysConfigBL.setValue(SYSCONFIG_MaxSelectionSize, 7, CLIENT, OrgId.ANY);

		assertThat(service.getMaxSelectionSize(CLIENT)).isEqualTo(7);
	}

	@Test
	void getMaxSelectionSize_orgRowIsIgnored()
	{
		sysConfigBL.setValue(SYSCONFIG_MaxSelectionSize, 7, CLIENT, OrgId.ANY);
		sysConfigBL.setValue(SYSCONFIG_MaxSelectionSize, 9, CLIENT, ORG);

		assertThat(service.getMaxSelectionSize(CLIENT)).isEqualTo(7);
	}
}
