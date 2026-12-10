package de.metas.connecttransport;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.cache.CCache;
import de.metas.cache.CacheMgt;
import de.metas.copy_with_details.template.CopyTemplate;
import de.metas.copy_with_details.template.CopyTemplateService;
import de.metas.security.TableAccessLevel;
import org.adempiere.ad.column.AdColumnId;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.POInfo;
import org.compiere.model.POInfoColumn;
import org.compiere.model.copy.ColumnCloningStrategy;
import org.compiere.model.copy.TableCloningEnabled;
import org.compiere.model.copy.TableDownlineCloningStrategy;
import org.compiere.model.copy.TableWhenChildCloningStrategy;
import org.compiere.model.copy.ValueToCopyType;
import org.compiere.util.DisplayType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Copy rules of the Connect-Transport columns: which values follow a copied record and which are reset.
 * <p>
 * The copy decisions are taken by {@link CopyTemplateService} (the record-copy support behind {@code CopyRecordFactory}
 * / {@code GeneralCopyRecordSupport}), from the {@code AD_Column.CloningStrategy} of the table's {@link POInfo}.
 * A unit test has no application dictionary, hence the POInfos are registered by reflection; the reset columns
 * (CloningStrategy {@code SK}) are not declared here but parsed from the module's migrations ({@code *_CT_cloning_strategies.sql} and the later ones that add a column),
 * so the migration is what this test pins. All other CT columns keep the default strategy (Auto) and are copied.
 */
public class CTCopyRulesTest
{
	private static final Path SQL_DIR = Paths.get("src/main/sql/postgresql/system/99-de.metas.connecttransport");
	private static final Pattern RESET_UPDATE = Pattern.compile(
			"SET\\s+CloningStrategy\\s*=\\s*'SK'.*?TableName\\s*=\\s*'(\\w+)'\\s*\\)\\s*AND\\s+ColumnName\\s+IN\\s*\\(([^)]*)\\)",
			Pattern.DOTALL);

	private CopyTemplateService copyTemplateService;
	private Map<String, Set<String>> resetColumnsByTable;

	@BeforeEach
	public void init() throws Exception
	{
		AdempiereTestHelper.get().init();
		resetColumnsByTable = parseResetColumns();

		final List<POInfo> poInfos = ImmutableList.of(
				poInfo("C_BPartner_Location", 540101, "C_BPartner_Location_ID",
						parentColumns("C_BPartner_ID"),
						I_C_BPartner_Location.COLUMNNAME_CT_DriverNote, I_C_BPartner_Location.COLUMNNAME_CT_TourType,
						I_C_BPartner_Location.COLUMNNAME_IsCT_DeliveryAllowed, I_C_BPartner_Location.COLUMNNAME_CT_TourNotificationEMail),
				poInfo("C_BPartner", 540102, "C_BPartner_ID",
						ImmutableSet.of(),
						I_C_BPartner.COLUMNNAME_IsCT_PriceInItemText),
				poInfo("C_Order", 540103, "C_Order_ID",
						ImmutableSet.of(),
						I_C_Order.COLUMNNAME_CT_TourType),
				poInfo("CT_BPartner_DeliveryDay", 540104, "CT_BPartner_DeliveryDay_ID",
						parentColumns("C_BPartner_ID"),
						"WeekDay"),
				poInfo("CT_DepotTimeWindow", 540105, "CT_DepotTimeWindow_ID",
						ImmutableSet.of(),
						"CT_TimeEarliest", "CT_TimeLatest", "M_Tour_ID", "M_Warehouse_ID"),
				poInfo("M_Shipper", 540106, "M_Shipper_ID",
						ImmutableSet.of(),
						"CT_CutOffTime", "CT_SendStartTime", "CT_FinalSendDelayMin", "CT_FinalSendRetryMin", "CT_FinalSendDeadlineMin", "CT_DeliveryAgreementText", "IsCT_Enabled"),
				poInfo("M_Warehouse", 540107, "M_Warehouse_ID", ImmutableSet.of(), "CT_PlaceId"),
				poInfo("M_Tour_Instance", 540108, "M_Tour_Instance_ID", ImmutableSet.of(), "CT_FinalSentAt"),
				poInfo("M_ShipmentSchedule", 540109, "M_ShipmentSchedule_ID", ImmutableSet.of(), "IsCT_Locked", "IsCT_Relevant", "IsCT_ReadyForPicking"),
				poInfo("M_Delivery_Planning", 540110, "M_Delivery_Planning_ID", ImmutableSet.of(),
						"CT_AssignedReceivedAt", "CT_DeliveryDate", "CT_ETA_Arrived", "CT_ETA_Done", "CT_LastEventAt", "CT_ResultAt", "CT_ResultCode",
						"CT_ResultText", "CT_ReEntryFromRunDate", "CT_RunDate", "CT_Send_ID", "CT_SentAt", "CT_Status", "CT_StopKey", "CT_StopSeqNo", "CT_Tour_ID", "CT_TourType", "IsCT_FinalSent"));
		registerPOInfos(poInfos);

		final Constructor<CopyTemplateService> constructor = CopyTemplateService.class.getDeclaredConstructor(Optional.class);
		constructor.setAccessible(true);
		copyTemplateService = constructor.newInstance(Optional.empty());
	}

	@AfterEach
	public void cleanUp()
	{
		CacheMgt.get().reset(); // drop the test POInfos
	}

	@Test
	public void bpartnerLocation_ctColumnsFollowTheCopy()
	{
		final CopyTemplate template = template("C_BPartner_Location");
		assertCopied(template,
				I_C_BPartner_Location.COLUMNNAME_CT_DriverNote,
				I_C_BPartner_Location.COLUMNNAME_IsCT_DeliveryAllowed,
				I_C_BPartner_Location.COLUMNNAME_CT_TourType,
				I_C_BPartner_Location.COLUMNNAME_CT_TourNotificationEMail);
	}

	@Test
	public void bpartner_priceInItemTextFollowsTheCopy()
	{
		assertCopied(template("C_BPartner"), I_C_BPartner.COLUMNNAME_IsCT_PriceInItemText);
	}

	/**
	 * Empirical outcome: the delivery days DO follow the C_BPartner copy. The template of the partner includes the child table, because
	 * C_BPartner downline strategy is Auto, CT_BPartner_DeliveryDay's when-child strategy and cloning flag are Auto/not-disabled (checked in the
	 * local DB: ad_table.downlinecloningstrategy / whenchildcloningstrategy / cloningenabled = 'A'), and C_BPartner_ID is its parent-link column.
	 */
	@Test
	public void bpartner_deliveryDayRowsFollowTheCopy()
	{
		final CopyTemplate template = template("C_BPartner");
		assertThat(template.hasChildTableName("CT_BPartner_DeliveryDay")).as("delivery day rows follow the C_BPartner copy").isTrue();

		final CopyTemplate child = template.getChildTemplates().stream()
				.filter(childTemplate -> "CT_BPartner_DeliveryDay".equals(childTemplate.getTableName()))
				.findFirst().get();
		assertThat(child.getLinkColumnName()).isEqualTo("C_BPartner_ID");
		assertCopied(child, "WeekDay");
	}

	@Test
	public void order_tourTypeOverrideFollowsTheCopy()
	{
		assertCopied(template("C_Order"), I_C_Order.COLUMNNAME_CT_TourType);
	}

	@Test
	public void shipperSettings_followTheCopy_enableFlagIsReset()
	{
		final CopyTemplate template = template("M_Shipper");
		assertCopied(template, "CT_CutOffTime", "CT_SendStartTime", "CT_FinalSendDelayMin", "CT_FinalSendRetryMin", "CT_FinalSendDeadlineMin", "CT_DeliveryAgreementText");
		assertReset(template, "IsCT_Enabled");
	}

	@Test
	public void depotTimeWindow_followsTheCopy()
	{
		assertCopied(template("CT_DepotTimeWindow"), "CT_TimeEarliest", "CT_TimeLatest");
	}

	@Test
	public void resetColumns_areNotCarriedToACopy()
	{
		assertReset(template("M_Warehouse"), "CT_PlaceId");
		assertReset(template("M_Tour_Instance"), "CT_FinalSentAt");
		assertReset(template("M_ShipmentSchedule"), "IsCT_Locked", "IsCT_Relevant", "IsCT_ReadyForPicking");
		assertReset(template("M_Delivery_Planning"),
				"CT_AssignedReceivedAt", "CT_DeliveryDate", "CT_ETA_Arrived", "CT_ETA_Done", "CT_LastEventAt", "CT_ResultAt", "CT_ResultCode",
				"CT_ResultText", "CT_ReEntryFromRunDate", "CT_RunDate", "CT_Send_ID", "CT_SentAt", "CT_Status", "CT_StopKey", "CT_StopSeqNo", "CT_Tour_ID", "CT_TourType", "IsCT_FinalSent");
	}

	/**
	 * The reset guard of the tables that are not copyable today: pins the exact CloningStrategy = 'SK' set the migration writes.
	 */
	@Test
	public void migrationSetsExactlyTheResetColumnsToSkip()
	{
		assertThat(resetColumnsByTable.keySet()).containsExactlyInAnyOrder("M_Warehouse", "M_Shipper", "M_Tour_Instance", "M_ShipmentSchedule", "M_Delivery_Planning");
		assertThat(resetColumnsByTable.get("M_Warehouse")).containsExactly("CT_PlaceId");
		assertThat(resetColumnsByTable.get("M_Shipper")).containsExactly("IsCT_Enabled");
		assertThat(resetColumnsByTable.get("M_Tour_Instance")).containsExactly("CT_FinalSentAt");
		assertThat(resetColumnsByTable.get("M_ShipmentSchedule")).containsExactlyInAnyOrder("IsCT_Locked", "IsCT_Relevant", "IsCT_ReadyForPicking");
		assertThat(resetColumnsByTable.get("M_Delivery_Planning")).hasSize(18).allMatch(name -> name.startsWith("CT_") || name.startsWith("IsCT_"));
	}

	// ------------------------------------------------------------------------------------------------------------------------------------

	private CopyTemplate template(final String tableName)
	{
		return copyTemplateService.getCopyTemplate(POInfo.getPOInfoNotNull(tableName));
	}

	private static void assertCopied(final CopyTemplate template, final String... columnNames)
	{
		for (final String columnName : columnNames)
		{
			assertThat(template.getValueToCopyType(columnName)).as("%s.%s", template.getTableName(), columnName).contains(ValueToCopyType.DIRECT_COPY);
		}
	}

	private static void assertReset(final CopyTemplate template, final String... columnNames)
	{
		for (final String columnName : columnNames)
		{
			assertThat(template.getValueToCopyType(columnName)).as("%s.%s", template.getTableName(), columnName).contains(ValueToCopyType.SKIP);
		}
	}

	private Map<String, Set<String>> parseResetColumns() throws IOException
	{
		final Map<String, Set<String>> result = new HashMap<>();
		final List<Path> files = new ArrayList<>();
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(SQL_DIR, "*.sql"))
		{
			stream.forEach(files::add);
		}
		assertThat(files).as("migration *_CT_cloning_strategies.sql in " + SQL_DIR.toAbsolutePath())
				.anyMatch(file -> file.getFileName().toString().endsWith("_CT_cloning_strategies.sql"));

		// every migration of the module may set CloningStrategy = 'SK' on a column of a copyable table
		for (final Path file : files)
		{
			final Matcher matcher = RESET_UPDATE.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
			while (matcher.find())
			{
				final Set<String> columns = result.computeIfAbsent(matcher.group(1), k -> new TreeSet<>());
				for (final String quoted : matcher.group(2).split(","))
				{
					columns.add(quoted.trim().replace("'", ""));
				}
			}
		}
		return result;
	}

	private static ImmutableSet<String> parentColumns(final String... names) {return ImmutableSet.copyOf(names);}

	private POInfo poInfo(
			final String tableName, final int adTableId, final String keyColumnName, final Set<String> parentColumnNames, final String... otherColumnNames) throws Exception
	{
		final Set<String> resetColumns = resetColumnsByTable.getOrDefault(tableName, ImmutableSet.of());
		final List<POInfoColumn> columns = new ArrayList<>();
		int seq = adTableId * 100;
		columns.add(column(seq++, tableName, keyColumnName, DisplayType.ID, true, false, ColumnCloningStrategy.Auto));
		columns.add(column(seq++, tableName, "IsActive", DisplayType.YesNo, false, false, ColumnCloningStrategy.Auto));
		for (final String parentColumnName : parentColumnNames)
		{
			columns.add(column(seq++, tableName, parentColumnName, DisplayType.TableDir, false, true, ColumnCloningStrategy.Auto));
		}
		for (final String columnName : otherColumnNames)
		{
			final ColumnCloningStrategy strategy = resetColumns.contains(columnName) ? ColumnCloningStrategy.Skip : ColumnCloningStrategy.Auto;
			columns.add(column(seq++, tableName, columnName, DisplayType.String, false, false, strategy));
		}

		final Class<?> headerClass = Class.forName(POInfo.class.getName() + "$POInfoHeader");
		final Object builder = invoke(headerClass, null, "builder");
		final Class<?> builderClass = builder.getClass();
		invoke(builderClass, builder, "tableName", String.class, tableName);
		invoke(builderClass, builder, "adTableId", AdTableId.class, AdTableId.ofRepoId(adTableId));
		invoke(builderClass, builder, "accessLevel", TableAccessLevel.class, TableAccessLevel.All);
		// the table flags as in the application dictionary: ad_table.cloningenabled / whenchildcloningstrategy / downlinecloningstrategy = 'A' (Auto)
		invoke(builderClass, builder, "cloningEnabled", TableCloningEnabled.class, TableCloningEnabled.Auto);
		invoke(builderClass, builder, "whenChildCloningStrategy", TableWhenChildCloningStrategy.class, TableWhenChildCloningStrategy.AllowCloning);
		invoke(builderClass, builder, "downlineCloningStrategy", TableDownlineCloningStrategy.class, TableDownlineCloningStrategy.Auto);
		final Object header = invoke(builderClass, builder, "build");

		final Constructor<POInfo> constructor = POInfo.class.getDeclaredConstructor(headerClass, List.class);
		constructor.setAccessible(true);
		return constructor.newInstance(header, columns);
	}

	private static void registerPOInfos(final List<POInfo> poInfos) throws ReflectiveOperationException
	{
		final Field cacheField = POInfo.class.getDeclaredField("poInfoMapCache");
		cacheField.setAccessible(true);
		@SuppressWarnings("unchecked") final CCache<Integer, POInfo.POInfoMap> cache = (CCache<Integer, POInfo.POInfoMap>)cacheField.get(null);
		cache.put(0, new POInfo.POInfoMap(poInfos));
	}

	private static Object invoke(final Class<?> clazz, final Object target, final String methodName) throws ReflectiveOperationException
	{
		final Method method = clazz.getDeclaredMethod(methodName);
		method.setAccessible(true);
		return method.invoke(target);
	}

	private static void invoke(final Class<?> clazz, final Object target, final String methodName, final Class<?> paramType, final Object value) throws ReflectiveOperationException
	{
		final Method method = clazz.getDeclaredMethod(methodName, paramType);
		method.setAccessible(true);
		method.invoke(target, value);
	}

	private static POInfoColumn column(
			final int adColumnId, final String tableName, final String columnName, final int displayType,
			final boolean isKey, final boolean isParent, final ColumnCloningStrategy cloningStrategy)
	{
		return new POInfoColumn(
				AdColumnId.ofRepoId(adColumnId),
				tableName,
				columnName,
				null, // columnSQL
				displayType,
				false, // isMandatory
				true, // isUpdateable
				null, // defaultLogic
				columnName, // columnLabel
				null, // columnDescription
				isKey,
				isParent,
				null, // AD_Reference_Value_ID
				null, // AD_Reference_Value_TableName
				-1, // AD_Reference_Value_KeyColumn_DisplayType
				null, // AD_Val_Rule_ID
				10, // fieldLength
				null, // valueMin
				null, // valueMax
				false, // isTranslated
				false, // isEncrypted
				true, // isAllowLogging
				-1, // AD_Sequence_ID
				cloningStrategy,
				false); // isIdentifier
	}
}
