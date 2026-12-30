package de.metas.connecttransport.audit;

import de.metas.audit.apirequest.config.ApiAuditConfig;
import de.metas.audit.apirequest.config.ApiAuditConfigRepository;
import de.metas.organization.OrgId;
import de.metas.util.web.audit.ApiAuditService;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_API_Audit_Config;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The foreign content of {@code /fileVerdict} (and the driver data of the other endpoints) must never reach {@code API_Request_Audit}:
 * the config shipped by migration {@value #MIGRATION} bypasses the audit and wins over every catch-all.
 * The selection is the real {@link ApiAuditService#getMatchingAuditConfig} (lowest SeqNo of the matching configs); the filter bypasses on {@code isBypassAudit}.
 */
public class CTApiAuditConfigTest
{
	private static final String MIGRATION = "5841800_CT_API_Audit_Config_bypass.sql";
	private static final Path MIGRATION_FILE = Paths.get("src/main/sql/postgresql/system/99-de.metas.connecttransport", MIGRATION);

	private ApiAuditService service;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		// the shipped catch-all of vanilla metasfresh (GET, then any method), and a customer catch-all that wraps responses, org-specific
		config(540000, 0, 9980, "GET", null, false, false);
		config(540001, 0, 9990, null, null, false, false);
		config(1000888, 1000000, 9980, null, null, false, true);
		config(540006, 0, 10, "POST", "**/externalsystem/externalstatus/**/error", false, true);
		configFromMigration();

		service = Mockito.mock(ApiAuditService.class, Mockito.CALLS_REAL_METHODS);
		ReflectionTestUtils.setField(service, "apiAuditConfigRepository", new ApiAuditConfigRepository());
		Env.setOrgId(Env.getCtx(), OrgId.ofRepoId(1000000));
	}

	@Test
	public void everyConnectTransportEndpoint_isBypassed_andNotWrapped_evenAgainstACustomerCatchAll()
	{
		for (final String[] call : new String[][] {
				{ "POST", "/api/v2/connecttransport/fileVerdict" },
				{ "POST", "/api/v2/connecttransport/events" },
				{ "POST", "/api/v2/connecttransport/pod" },
				{ "POST", "/api/v2/connecttransport/importError" },
				{ "GET", "/api/v2/connecttransport/fetchConfig" } })
		{
			final ApiAuditConfig matching = matching(call[0], call[1]).orElseThrow(() -> new AssertionError("no config for " + call[1]));

			assertThat(matching.isBypassAudit()).as(call[1]).isTrue();
			assertThat(matching.isWrapApiResponse()).as(call[1]).isFalse();
		}
	}

	@Test
	public void otherEndpoints_stillGetTheCatchAll()
	{
		final ApiAuditConfig matching = matching("POST", "/api/v2/orders/sales/candidates/bulk").orElseThrow(AssertionError::new);

		assertThat(matching.isBypassAudit()).isFalse();
		assertThat(matching.getApiAuditConfigId().getRepoId()).isEqualTo(1000888);
	}

	private Optional<ApiAuditConfig> matching(final String method, final String path)
	{
		final MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		request.setServerName("localhost");
		request.setServerPort(8282);
		request.setContentType("application/json");
		return service.getMatchingAuditConfig(request);
	}

	private static void config(final int id, final int orgId, final int seqNo, final String method, final String pathPrefix, final boolean bypass, final boolean wrap)
	{
		final I_API_Audit_Config record = InterfaceWrapperHelper.newInstance(I_API_Audit_Config.class);
		record.setAPI_Audit_Config_ID(id);
		record.setAD_Org_ID(orgId);
		record.setSeqNo(seqNo);
		record.setMethod(method);
		record.setPathPrefix(pathPrefix);
		record.setIsBypassAudit(bypass);
		record.setIsWrapApiResponse(wrap);
		InterfaceWrapperHelper.saveRecord(record);
	}

	/** Takes the values of the shipped migration, so this test fails when the migration changes or is removed. */
	private static void configFromMigration()
	{
		final String sql = readMigration();
		final Matcher matcher = Pattern.compile("INSERT INTO API_Audit_Config \\(([^)]*)\\)\\s*VALUES \\(([^;]*)\\)\\s*;", Pattern.DOTALL).matcher(sql);
		assertThat(matcher.find()).as("INSERT INTO API_Audit_Config in " + MIGRATION).isTrue();
		final String[] columns = matcher.group(1).split("\\s*,\\s*");
		final String[] values = matcher.group(2).replaceAll("TO_TIMESTAMP\\([^)]*\\)", "TS").split(",(?=(?:[^']*'[^']*')*[^']*$)");
		assertThat(values).hasSameSizeAs(columns);
		final Map<String, String> byColumn = new HashMap<>();
		for (int i = 0; i < columns.length; i++)
		{
			byColumn.put(columns[i].trim().toLowerCase(), values[i].replaceAll("/\\*.*?\\*/", "").trim().replace("'", ""));
		}
		assertThat(byColumn.get("isactive")).isEqualTo("Y");
		config(Integer.parseInt(byColumn.get("api_audit_config_id")),
				Integer.parseInt(byColumn.get("ad_org_id")),
				Integer.parseInt(byColumn.get("seqno")),
				"NULL".equals(byColumn.get("method")) ? null : byColumn.get("method"),
				byColumn.get("pathprefix"),
				"Y".equals(byColumn.get("isbypassaudit")),
				"Y".equals(byColumn.get("iswrapapiresponse")));
	}

	private static String readMigration()
	{
		try
		{
			return new String(Files.readAllBytes(MIGRATION_FILE), StandardCharsets.UTF_8);
		}
		catch (final IOException e)
		{
			throw new AssertionError("Missing " + MIGRATION_FILE.toAbsolutePath(), e);
		}
	}
}
