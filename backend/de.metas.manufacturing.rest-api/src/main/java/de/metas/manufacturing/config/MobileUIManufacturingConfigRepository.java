package de.metas.manufacturing.config;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.cache.CCache;
import de.metas.user.UserId;
import de.metas.util.OptionalBoolean;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.AttributeId;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.mm.attributes.api.IAttributeDAO;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.model.I_MobileUI_MFG_Config;
import org.compiere.model.I_MobileUI_MFG_Config_Attribute;
import org.compiere.model.I_MobileUI_UserProfile_MFG;
import org.compiere.util.Env;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

/**
 * Repository Tables: MobileUI_MFG_Config, MobileUI_UserProfile_MFG, MobileUI_MFG_Config_Attribute
 * Repository Cluster: MobileUIManufacturingConfigRepository
 */
@Repository
public class MobileUIManufacturingConfigRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IAttributeDAO attributeDAO = Services.get(IAttributeDAO.class);

	// Lot number + Best-before date are editable BY DEFAULT, so a tenant with no MobileUI_MFG_Config
	// row still gets both editable.
	private static final MobileUIManufacturingConfig DEFAULT_CONFIG = MobileUIManufacturingConfig.builder()
			.isScanResourceRequired(OptionalBoolean.FALSE)
			.isAllowIssuingAnyHU(OptionalBoolean.FALSE)
			.receiveUnitType(ReceiveUnitType.CU)
			.editableAttributeCodesInOrder(ImmutableList.of(AttributeConstants.ATTR_LotNumber, AttributeConstants.ATTR_BestBeforeDate))
			.isAllowFinishedGoodsReceiveToLU(OptionalBoolean.TRUE)
			.isAllowFinishedGoodsReceiveToTU(OptionalBoolean.TRUE)
			.isSkipFinishedGoodsReceiveTargetStep(OptionalBoolean.FALSE)
			.isCaptureCatchWeightAtReceipt(OptionalBoolean.TRUE)
			.isAllowReceiveWithoutPackingItem(OptionalBoolean.FALSE)
			.isAllowEmptyingHUs(OptionalBoolean.TRUE)
			.isConfirmEmptyingHU(OptionalBoolean.TRUE)
			.isFinishedGoodsCatchWeightScanRequired(OptionalBoolean.FALSE)
			.isEnforceRawMaterialIssue(OptionalBoolean.TRUE)
			.build();

	private final CCache<UserId, Optional<MobileUIManufacturingConfig>> userConfigsCache = CCache.<UserId, Optional<MobileUIManufacturingConfig>>builder()
			.tableName(I_MobileUI_UserProfile_MFG.Table_Name)
			.build();

	private final CCache<ClientId, Optional<MobileUIManufacturingConfig>> globalConfigsCache = CCache.<ClientId, Optional<MobileUIManufacturingConfig>>builder()
			.tableName(I_MobileUI_MFG_Config.Table_Name)
			.additionalTableNamesToResetFor(ImmutableList.of(I_MobileUI_MFG_Config_Attribute.Table_Name))
			.build();

	@NonNull
	public MobileUIManufacturingConfig getConfig(@Nullable final UserId userId, @NonNull final ClientId clientId)
	{
		final MobileUIManufacturingConfig userConfig = userId != null ? getUserConfig(userId) : null;
		final MobileUIManufacturingConfig globalConfig = getGlobalConfig(clientId);

		final MobileUIManufacturingConfig merged = MobileUIManufacturingConfig.merge(userConfig, globalConfig, DEFAULT_CONFIG)
				.orElse(DEFAULT_CONFIG);

		// Row-existence gate for the editable-attribute list (the only emptiness-sensitive field): when a
		// MobileUI_MFG_Config row EXISTS, its active list is authoritative even when empty - an explicit
		// "nothing editable" opt-out must be respected, not silently re-enabled to the Lot/Best-before DEFAULT.
		// Only when NO global row exists do we fall back to the DEFAULT list. Per-user editable lists do not
		// exist in v1 (global-only), so global-row existence is the gate.
		if (globalConfig != null)
		{
			return merged.toBuilder()
					.editableAttributeCodesInOrder(globalConfig.getEditableAttributeCodesInOrder())
					.build();
		}
		return merged;
	}

	/** The client-wide config, or the built-in default when the client has none yet. */
	@NonNull
	public MobileUIManufacturingConfig getGlobalConfigOrDefault(@NonNull final ClientId clientId)
	{
		final MobileUIManufacturingConfig globalConfig = getGlobalConfig(clientId);
		return globalConfig != null ? globalConfig : DEFAULT_CONFIG;
	}

	private MobileUIManufacturingConfig getUserConfig(@NonNull final UserId userId)
	{
		//noinspection DataFlowIssue
		return userConfigsCache.getOrLoad(userId, this::retrieveUserConfig).orElse(null);
	}

	public MobileUIManufacturingConfig getGlobalConfig(@NonNull final ClientId clientId)
	{
		//noinspection DataFlowIssue
		return globalConfigsCache.getOrLoad(clientId, this::retrieveGlobalConfig).orElse(null);
	}

	private Optional<MobileUIManufacturingConfig> retrieveUserConfig(@NonNull final UserId userId)
	{
		return retrieveUserConfigRecord(userId)
				.filter(I_MobileUI_UserProfile_MFG::isActive)
				.map(MobileUIManufacturingConfigRepository::fromRecord);
	}

	private Optional<I_MobileUI_UserProfile_MFG> retrieveUserConfigRecord(final @NonNull UserId userId)
	{
		// No active-records filter on purpose: this method is shared by the read path
		// (retrieveUserConfig filters IsActive='N' out in Java, treating it as "no config")
		// and the save path (saveUserConfig reactivates an existing inactive row instead of
		// inserting a duplicate). Filtering here would break that save-path reactivation.
		return queryBL.createQueryBuilder(I_MobileUI_UserProfile_MFG.class)
				.addEqualsFilter(I_MobileUI_UserProfile_MFG.COLUMNNAME_AD_User_ID, userId)
				.create()
				.firstOnlyOptional(I_MobileUI_UserProfile_MFG.class);
	}

	private static MobileUIManufacturingConfig fromRecord(@NonNull final I_MobileUI_UserProfile_MFG record)
	{
		return MobileUIManufacturingConfig.builder()
				.isScanResourceRequired(OptionalBoolean.ofNullableString(record.getIsScanResourceRequired()))
				.isAllowIssuingAnyHU(OptionalBoolean.ofNullableString(record.getIsAllowIssuingAnyHU()))
				.receiveUnitType(ReceiveUnitType.ofNullableCode(record.getReceiveUnitType()))
				// no per-user editable-attribute override in v1 (global-only) - always empty, so the merge
				// (see MobileUIManufacturingConfig#fallbackTo) falls through to the global config's list.
				.editableAttributeCodesInOrder(ImmutableList.of())
				.isAllowFinishedGoodsReceiveToLU(OptionalBoolean.ofNullableString(record.getIsAllowFinishedGoodsReceiveToLU()))
				.isAllowFinishedGoodsReceiveToTU(OptionalBoolean.ofNullableString(record.getIsAllowFinishedGoodsReceiveToTU()))
				.isSkipFinishedGoodsReceiveTargetStep(OptionalBoolean.ofNullableString(record.getIsSkipFinishedGoodsReceiveTargetStep()))
				.isCaptureCatchWeightAtReceipt(OptionalBoolean.ofNullableString(record.getIsCaptureCatchWeightAtReceipt()))
				.isAllowReceiveWithoutPackingItem(OptionalBoolean.ofNullableString(record.getIsAllowReceiveWithoutPackingItem()))
				.isFinishedGoodsCatchWeightScanRequired(OptionalBoolean.ofNullableString(record.getIsFinishedGoodsCatchWeightScanRequired()))
				.isEnforceRawMaterialIssue(OptionalBoolean.ofNullableString(record.getIsEnforceRawMaterialIssue()))
				.build();
	}

	private static void updateRecord(@NonNull final I_MobileUI_UserProfile_MFG record, @NonNull final MobileUIManufacturingConfig from)
	{
		record.setIsScanResourceRequired(from.getIsScanResourceRequired().toBooleanString());
		record.setIsAllowIssuingAnyHU(from.getIsAllowIssuingAnyHU().toBooleanString());
		record.setReceiveUnitType(from.getReceiveUnitType() != null ? from.getReceiveUnitType().getCode() : null);
		record.setIsAllowFinishedGoodsReceiveToLU(from.getIsAllowFinishedGoodsReceiveToLU().toBooleanString());
		record.setIsAllowFinishedGoodsReceiveToTU(from.getIsAllowFinishedGoodsReceiveToTU().toBooleanString());
		record.setIsSkipFinishedGoodsReceiveTargetStep(from.getIsSkipFinishedGoodsReceiveTargetStep().toBooleanString());
		record.setIsCaptureCatchWeightAtReceipt(from.getIsCaptureCatchWeightAtReceipt().toBooleanString());
		record.setIsAllowReceiveWithoutPackingItem(from.getIsAllowReceiveWithoutPackingItem().toBooleanString());
		record.setIsFinishedGoodsCatchWeightScanRequired(from.getIsFinishedGoodsCatchWeightScanRequired().toBooleanString());
		record.setIsEnforceRawMaterialIssue(from.getIsEnforceRawMaterialIssue().toBooleanString());
	}

	private Optional<MobileUIManufacturingConfig> retrieveGlobalConfig(@NonNull final ClientId clientId)
	{
		// IsActive='N' is filtered in Java (treated as "no config"), mirroring retrieveUserConfig: the record
		// lookup below is shared with the save paths, which must find and reactivate an inactive row.
		return retrieveGlobalConfigRecord(clientId)
				.filter(I_MobileUI_MFG_Config::isActive)
				.map(this::fromRecord);
	}

	private MobileUIManufacturingConfig fromRecord(@NonNull final I_MobileUI_MFG_Config record)
	{
		return MobileUIManufacturingConfig.builder()
				.isScanResourceRequired(OptionalBoolean.ofBoolean(record.isScanResourceRequired()))
				.isAllowIssuingAnyHU(OptionalBoolean.ofBoolean(record.isAllowIssuingAnyHU()))
				.receiveUnitType(ReceiveUnitType.ofNullableCode(record.getReceiveUnitType()))
				.editableAttributeCodesInOrder(retrieveEditableAttributeCodesInOrder(record.getMobileUI_MFG_Config_ID()))
				.isAllowFinishedGoodsReceiveToLU(OptionalBoolean.ofBoolean(record.isAllowFinishedGoodsReceiveToLU()))
				.isAllowFinishedGoodsReceiveToTU(OptionalBoolean.ofBoolean(record.isAllowFinishedGoodsReceiveToTU()))
				.isSkipFinishedGoodsReceiveTargetStep(OptionalBoolean.ofBoolean(record.isSkipFinishedGoodsReceiveTargetStep()))
				.isCaptureCatchWeightAtReceipt(OptionalBoolean.ofBoolean(record.isCaptureCatchWeightAtReceipt()))
				.isAllowReceiveWithoutPackingItem(OptionalBoolean.ofBoolean(record.isAllowReceiveWithoutPackingItem()))
				.isAllowEmptyingHUs(OptionalBoolean.ofBoolean(record.isAllowEmptyingHUs()))
				.isConfirmEmptyingHU(OptionalBoolean.ofBoolean(record.isConfirmEmptyingHU()))
				.isFinishedGoodsCatchWeightScanRequired(OptionalBoolean.ofBoolean(record.isFinishedGoodsCatchWeightScanRequired()))
				.isEnforceRawMaterialIssue(OptionalBoolean.ofBoolean(record.isEnforceRawMaterialIssue()))
				.build();
	}

	/**
	 * Reads the {@code MobileUI_MFG_Config_Attribute} child rows of the given config (active rows, ascending
	 * {@code SeqNo}) and resolves them to their {@link AttributeCode}s in that order.
	 * Pattern reference: {@code HUManagerProfileRepository#retrieveDisplayedAttributeIdsInOrder}.
	 */
	@NonNull
	private ImmutableList<AttributeCode> retrieveEditableAttributeCodesInOrder(final int mobileUIMFGConfigId)
	{
		final List<AttributeId> orderedAttributeIds = queryBL.createQueryBuilder(I_MobileUI_MFG_Config_Attribute.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_MobileUI_MFG_Config_Attribute.COLUMNNAME_MobileUI_MFG_Config_ID, mobileUIMFGConfigId)
				.orderBy(I_MobileUI_MFG_Config_Attribute.COLUMNNAME_SeqNo)
				.orderBy(I_MobileUI_MFG_Config_Attribute.COLUMNNAME_MobileUI_MFG_Config_Attribute_ID)
				.create()
				.stream()
				.map(record -> AttributeId.ofRepoId(record.getM_Attribute_ID()))
				.collect(ImmutableList.toImmutableList());

		return attributeDAO.getOrderedAttributeCodesByIds(orderedAttributeIds);
	}

	private static void updateGlobalRecord(@NonNull final I_MobileUI_MFG_Config record, @NonNull final MobileUIManufacturingConfig from)
	{
		record.setIsScanResourceRequired(from.getIsScanResourceRequired().isTrue());
		record.setIsAllowIssuingAnyHU(from.getIsAllowIssuingAnyHU().isTrue());
		record.setIsAllowEmptyingHUs(from.getIsAllowEmptyingHUs().isTrue());
		record.setIsConfirmEmptyingHU(from.getIsConfirmEmptyingHU().isTrue());
		// unset = on, as the column default and DEFAULT_CONFIG
		record.setIsEnforceRawMaterialIssue(from.getIsEnforceRawMaterialIssue().orElseTrue());
	}

	public void saveUserConfig(@NonNull final MobileUIManufacturingConfig newConfig, @NonNull final UserId userId)
	{
		final I_MobileUI_UserProfile_MFG record = retrieveUserConfigRecord(userId).orElseGet(() -> InterfaceWrapperHelper.newInstance(I_MobileUI_UserProfile_MFG.class));
		record.setIsActive(true);
		record.setAD_User_ID(userId.getRepoId());
		updateRecord(record, newConfig);
		InterfaceWrapperHelper.save(record);
	}

	private Optional<I_MobileUI_MFG_Config> retrieveGlobalConfigRecord(@NonNull final ClientId clientId)
	{
		// No active-records filter on purpose - mirrors retrieveUserConfigRecord: this is the save-path lookup,
		// which must find (and reactivate) an existing-but-inactive row instead of inserting a duplicate.
		return queryBL.createQueryBuilder(I_MobileUI_MFG_Config.class)
				.addEqualsFilter(I_MobileUI_MFG_Config.COLUMNNAME_AD_Client_ID, clientId)
				.create()
				.firstOnlyOptional(I_MobileUI_MFG_Config.class);
	}

	/**
	 * Test/admin-masterdata write path for the global editable-attribute list (v1 is global-only - see
	 * {@link MobileUIManufacturingConfig#getEditableAttributeCodesInOrder()}). Upserts the {@code MobileUI_MFG_Config}
	 * row for the given client (creating one with column defaults if none exists yet) and replaces its
	 * {@code MobileUI_MFG_Config_Attribute} child rows to match the given ordered list: an attribute already
	 * present is reactivated/reordered in place, a new one is created, and an active row whose attribute is no
	 * longer in the list is deactivated. Deliberately independent of {@link #saveUserConfig} - that path only
	 * persists the per-user flags (this list is not one of them, see {@code fromRecord}'s always-empty read).
	 */
	public void saveGlobalEditableAttributeCodesInOrder(@NonNull final ClientId clientId, @NonNull final List<AttributeCode> attributeCodesInOrder)
	{
		// AD_Client_ID is not exposed via a setter on I_MobileUI_MFG_Config (system column) - a freshly
		// created record picks up the CURRENT session's client, which callers of this masterdata/test path
		// always run as clientId anyway.
		final I_MobileUI_MFG_Config record = retrieveGlobalConfigRecord(clientId)
				.orElseGet(() -> InterfaceWrapperHelper.newInstance(I_MobileUI_MFG_Config.class));
		record.setIsActive(true);
		InterfaceWrapperHelper.save(record);

		saveEditableAttributeChildRows(record.getMobileUI_MFG_Config_ID(), attributeCodesInOrder);
	}

	private void saveEditableAttributeChildRows(final int mobileUIMFGConfigId, @NonNull final List<AttributeCode> attributeCodesInOrder)
	{
		final Map<AttributeId, I_MobileUI_MFG_Config_Attribute> existingByAttributeId = queryBL.createQueryBuilder(I_MobileUI_MFG_Config_Attribute.class)
				.addEqualsFilter(I_MobileUI_MFG_Config_Attribute.COLUMNNAME_MobileUI_MFG_Config_ID, mobileUIMFGConfigId)
				.create()
				.stream()
				.collect(ImmutableMap.toImmutableMap(
						record -> AttributeId.ofRepoId(record.getM_Attribute_ID()),
						record -> record));

		final Set<AttributeId> keptAttributeIds = new HashSet<>();
		int seqNo = 10;
		for (final AttributeCode attributeCode : attributeCodesInOrder)
		{
			final AttributeId attributeId = attributeDAO.getAttributeIdByCode(attributeCode);
			if (!keptAttributeIds.add(attributeId))
			{
				// duplicate attribute code in the same call - keep the first occurrence's row/SeqNo, don't
				// create a second active row for the same attribute (existingByAttributeId is a fixed snapshot
				// and would not see the row just created/saved for the first occurrence).
				continue;
			}

			final I_MobileUI_MFG_Config_Attribute childRecord = existingByAttributeId.getOrDefault(
					attributeId,
					InterfaceWrapperHelper.newInstance(I_MobileUI_MFG_Config_Attribute.class));
			childRecord.setMobileUI_MFG_Config_ID(mobileUIMFGConfigId);
			childRecord.setM_Attribute_ID(attributeId.getRepoId());
			childRecord.setSeqNo(seqNo);
			childRecord.setIsActive(true);
			InterfaceWrapperHelper.save(childRecord);

			seqNo += 10;
		}

		existingByAttributeId.forEach((attributeId, childRecord) -> {
			if (!keptAttributeIds.contains(attributeId) && childRecord.isActive())
			{
				childRecord.setIsActive(false);
				InterfaceWrapperHelper.save(childRecord);
			}
		});
	}

	/**
	 * Test-support entry point: {@code MobileUI_MFG_Config} has no production save path (only the
	 * per-user profile is user-editable), but the frontend-testing masterdata harness needs one to
	 * deterministically drive {@code IsAllowEmptyingHUs} / {@code IsConfirmEmptyingHU} for E2E specs
	 * (see {@code MobileConfigManufacturingCommand}). Upserts the single row for the given client.
	 * Mirrors the pre-existing {@link #saveUserConfig}, whose only caller is likewise that harness.
	 */
	public void saveGlobalConfig(@NonNull final MobileUIManufacturingConfig newConfig, @NonNull final ClientId clientId)
	{
		// The generated model exposes getAD_Client_ID() but deliberately NO setter, so a new record's
		// AD_Client_ID is assigned by the framework from the ambient context. To make sure a new row lands
		// under the passed clientId (not whatever the caller's ambient context happens to be), the record is
		// created against a local context that has clientId forced into it -- the same idiom used e.g. by
		// C_Flatrate_Term / PrintingQueueBL / InboundEMailService / WorkPackageQueue.
		final I_MobileUI_MFG_Config record = retrieveGlobalConfigRecord(clientId).orElseGet(() -> newGlobalConfigRecord(clientId));
		record.setIsActive(true);
		updateGlobalRecord(record, newConfig);
		InterfaceWrapperHelper.save(record);
	}

	private static I_MobileUI_MFG_Config newGlobalConfigRecord(@NonNull final ClientId clientId)
	{
		final Properties localCtx = Env.deriveCtx(Env.getCtx());
		Env.setContext(localCtx, Env.CTXNAME_AD_Client_ID, clientId.getRepoId());

		return InterfaceWrapperHelper.newInstance(I_MobileUI_MFG_Config.class, localCtx);
	}

}
