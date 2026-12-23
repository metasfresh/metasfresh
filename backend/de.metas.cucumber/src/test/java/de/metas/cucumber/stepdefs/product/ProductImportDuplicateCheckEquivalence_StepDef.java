package de.metas.cucumber.stepdefs.product;

import com.google.common.collect.ImmutableSet;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.product.impexp.MProductImportTableSqlUpdater;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_I_Product;
import org.compiere.util.DB;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compares the three "not unique" checks of the product import (search key, UPC, vendor product number) between
 * a fixed copy of their correlated-subquery form and the form the production code builds.
 * <p>
 * The staging rows are created directly (not through the import process), so that every column that takes part
 * in a check can be set, including rows of a second client and rows that are already imported.
 * All checks compare rows of one organisation, so with organisations of its own a scenario is independent of all other staging rows.
 */
@RequiredArgsConstructor
public class ProductImportDuplicateCheckEquivalence_StepDef
{
	/** The correlated form of the checks: per-organisation duplicate checks, copied verbatim. */
	private static final String OLD_WHERE_VALUE_NOT_UNIQUE = " AND (AD_Org_ID, Value) IN (SELECT AD_Org_ID, Value FROM I_Product ii WHERE i.AD_Client_ID=ii.AD_Client_ID  and I_IsImported <> 'Y' GROUP BY AD_Org_ID, Value, m_pricelist_version_name, M_HU_PI_Value, qtycu HAVING COUNT(*) > 1)";
	private static final String OLD_WHERE_UPC_NOT_UNIQUE = " AND (AD_Org_ID, UPC) IN (SELECT AD_Org_ID, UPC FROM I_Product ii WHERE i.AD_Client_ID=ii.AD_Client_ID GROUP BY AD_Org_ID, UPC, value, m_pricelist_version_name, M_HU_PI_Value, qtycu HAVING COUNT(*) > 1)";
	private static final String OLD_WHERE_VENDOR_PRODUCT_NO_NOT_UNIQUE = " AND (AD_Org_ID, C_BPartner_ID, VendorProductNo) IN "
			+ " (SELECT AD_Org_ID, C_BPartner_ID, VendorProductNo FROM I_Product ii WHERE i.AD_Client_ID=ii.AD_Client_ID GROUP BY AD_Org_ID, C_BPartner_ID, VendorProductNo, value, m_pricelist_version_name HAVING COUNT(*) > 1)";

	private static final String EXTRA_VALUE_AND_UPC = " AND i.IsScalePrice<>'Y'";
	private static final String EXTRA_VENDOR = " AND i.C_BPartner_ID IS NOT NULL";
	/** The new form validates active staging rows only. */
	private static final String EXTRA_ACTIVE_ONLY = " AND COALESCE(i.IsActive,'Y')='Y'";

	private static final String NONE = "-";

	@NonNull private final AD_Org_StepDefData orgTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final Map<String, Integer> iProductIdByIdentifier = new LinkedHashMap<>();

	/**
	 * Columns: <b>Identifier</b> (required), <b>AD_Org_ID.Identifier</b> (required), <b>AD_Client_ID</b> (optional, default: the test client),
	 * <b>Value</b>, <b>UPC</b>, <b>C_BPartner_ID.Identifier</b>, <b>VendorProductNo</b>, <b>M_PriceList_Version_Name</b>,
	 * <b>M_HU_PI_Value</b>, <b>QtyCU</b>, <b>I_IsImported</b> (default N), <b>IsActive</b> (default Y), <b>IsScalePrice</b> (default N).
	 * A blank cell is NULL.
	 */
	@Given("metasfresh contains I_Product duplicate check rows:")
	public void metasfresh_contains_I_Product_duplicate_check_rows(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createRow);
	}

	private void createRow(@NonNull final DataTableRow row)
	{
		final String identifier = row.getAsIdentifier().getAsString();
		final int orgId = orgTable.getIdAsInt(row.getAsIdentifier("AD_Org_ID"));
		final int clientId = row.getAsOptionalInt("AD_Client_ID").orElse(StepDefConstants.CLIENT_ID.getRepoId());
		final Integer bpartnerId = row.getAsOptionalIdentifier("C_BPartner_ID")
				.map(bpartnerIdentifier -> bpartnerTable.getId(bpartnerIdentifier).getRepoId())
				.orElse(null);
		final BigDecimal qtyCU = row.getAsOptionalBigDecimal("QtyCU").orElse(null);

		final I_I_Product record = InterfaceWrapperHelper.newInstance(I_I_Product.class);
		InterfaceWrapperHelper.saveRecord(record);
		iProductIdByIdentifier.put(identifier, record.getI_Product_ID());

		// Not via the setters: saving fills empty columns with defaults (e.g. C_BPartner_ID from the context) and always uses the client of the context,
		// but a blank cell shall be NULL and some rows belong to another client.
		final int countUpdated = queryBL.createQueryBuilderOutOfTrx(I_I_Product.class)
				.addEqualsFilter(I_I_Product.COLUMNNAME_I_Product_ID, record.getI_Product_ID())
				.create()
				.updateDirectly()
				.addSetColumnValue(I_I_Product.COLUMNNAME_AD_Client_ID, clientId)
				.addSetColumnValue(I_I_Product.COLUMNNAME_AD_Org_ID, orgId)
				.addSetColumnValue(I_I_Product.COLUMNNAME_IsActive, optionalString(row, "IsActive", "Y"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_I_IsImported, optionalString(row, "I_IsImported", "N"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_IsScalePrice, optionalString(row, "IsScalePrice", "N"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_Value, blankToNull(row, "Value"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_UPC, blankToNull(row, "UPC"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_C_BPartner_ID, bpartnerId)
				.addSetColumnValue(I_I_Product.COLUMNNAME_VendorProductNo, blankToNull(row, "VendorProductNo"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_M_PriceList_Version_Name, blankToNull(row, "M_PriceList_Version_Name"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_M_HU_PI_Value, blankToNull(row, "M_HU_PI_Value"))
				.addSetColumnValue(I_I_Product.COLUMNNAME_QtyCU, qtyCU)
				.execute();
		assertThat(countUpdated).as("updated rows of I_Product[%s]", identifier).isEqualTo(1);
	}

	private static String optionalString(@NonNull final DataTableRow row, @NonNull final String columnName, @NonNull final String defaultValue)
	{
		final String value = blankToNull(row, columnName);
		return value != null ? value : defaultValue;
	}

	private static String blankToNull(@NonNull final DataTableRow row, @NonNull final String columnName)
	{
		return row.getAsOptionalString(columnName).map(StringUtils::trimBlankToNull).orElse(null);
	}

	@Then("the old and new duplicate checks flag the same I_Product rows")
	public void the_old_and_new_duplicate_checks_flag_the_same_rows()
	{
		for (final Check_ check : Check_.values())
		{
			final Set<String> oldFlagged = flaggedByOldSql(check);
			final Set<String> newFlagged = flaggedByNewSql(check);
			assertThat(oldFlagged).as("rows flagged by the old %s check (a vacuous pass is no pass)", check.checkName).isNotEmpty();
			assertThat(newFlagged).as("rows flagged by the new %s check", check.checkName).isEqualTo(oldFlagged);
		}
	}

	@Then("for the {word} check the old SQL flags {string} and the new SQL flags {string}")
	public void for_the_check_the_old_SQL_flags_and_the_new_SQL_flags(
			@NonNull final String checkName,
			@NonNull final String expectedOld,
			@NonNull final String expectedNew)
	{
		final Check_ check = Check_.ofName(checkName);
		assertThat(flaggedByOldSql(check)).as("rows flagged by the old %s check", check.checkName).isEqualTo(parseIdentifiers(expectedOld));
		assertThat(flaggedByNewSql(check)).as("rows flagged by the new %s check", check.checkName).isEqualTo(parseIdentifiers(expectedNew));
	}

	private Set<String> flaggedByOldSql(@NonNull final Check_ check)
	{
		return flagged(check.extraWhere + check.oldPredicate);
	}

	private Set<String> flaggedByNewSql(@NonNull final Check_ check)
	{
		return flagged(check.extraWhere + EXTRA_ACTIVE_ONLY + check.newPredicate.get());
	}

	private Set<String> flagged(@NonNull final String whereClause)
	{
		Check.assumeNotEmpty(iProductIdByIdentifier, "the scenario has I_Product rows");

		final String sql = "SELECT i.I_Product_ID FROM I_Product i WHERE i.I_IsImported<>'Y'" + whereClause
				+ " AND i.I_Product_ID IN (" + iProductIdByIdentifier.values().stream().map(String::valueOf).collect(Collectors.joining(",")) + ")";

		final Set<Integer> flaggedIds = DB.retrieveRowsOutOfTrx(sql, null, rs -> rs.getInt(1)).stream().collect(Collectors.toSet());

		final Map<Integer, String> identifierById = new HashMap<>();
		iProductIdByIdentifier.forEach((identifier, id) -> identifierById.put(id, identifier));
		return flaggedIds.stream().map(identifierById::get).collect(Collectors.toCollection(TreeSet::new));
	}

	private static Set<String> parseIdentifiers(@NonNull final String commaSeparated)
	{
		if (NONE.equals(commaSeparated.trim()))
		{
			return ImmutableSet.of();
		}
		final Set<String> identifiers = new TreeSet<>();
		for (final String identifier : commaSeparated.split(","))
		{
			identifiers.add(identifier.trim());
		}
		return identifiers;
	}

	@After
	public void deleteCreatedRows()
	{
		if (iProductIdByIdentifier.isEmpty())
		{
			return;
		}
		queryBL.createQueryBuilderOutOfTrx(I_I_Product.class)
				.addInArrayFilter(I_I_Product.COLUMNNAME_I_Product_ID, iProductIdByIdentifier.values())
				.create()
				.deleteDirectly();
		iProductIdByIdentifier.clear();
	}

	private enum Check_
	{
		VALUE("Value", EXTRA_VALUE_AND_UPC, OLD_WHERE_VALUE_NOT_UNIQUE, MProductImportTableSqlUpdater::sqlWhereValueNotUnique),
		UPC("UPC", EXTRA_VALUE_AND_UPC, OLD_WHERE_UPC_NOT_UNIQUE, MProductImportTableSqlUpdater::sqlWhereUpcNotUnique),
		VENDOR("vendor", EXTRA_VENDOR, OLD_WHERE_VENDOR_PRODUCT_NO_NOT_UNIQUE, MProductImportTableSqlUpdater::sqlWhereVendorProductNoNotUnique);

		private final String checkName;
		private final String extraWhere;
		private final String oldPredicate;
		private final Supplier<String> newPredicate;

		Check_(final String checkName, final String extraWhere, final String oldPredicate, final Supplier<String> newPredicate)
		{
			this.checkName = checkName;
			this.extraWhere = extraWhere;
			this.oldPredicate = oldPredicate;
			this.newPredicate = newPredicate;
		}

		static Check_ ofName(final String checkName)
		{
			for (final Check_ check : values())
			{
				if (check.checkName.equals(checkName))
				{
					return check;
				}
			}
			throw new IllegalArgumentException("Unknown duplicate check: " + checkName + " (expected Value, UPC or vendor)");
		}
	}
}
