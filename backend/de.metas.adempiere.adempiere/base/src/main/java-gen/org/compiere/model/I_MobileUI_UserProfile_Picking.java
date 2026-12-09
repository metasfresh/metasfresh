package org.compiere.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for MobileUI_UserProfile_Picking
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_MobileUI_UserProfile_Picking 
{

	String Table_Name = "MobileUI_UserProfile_Picking";

//	/** AD_Table_ID=542373 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Get Client.
	 * Client/Tenant for this installation.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Client_ID();

	String COLUMNNAME_AD_Client_ID = "AD_Client_ID";

	/**
	 * Set Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAD_Org_ID (int AD_Org_ID);

	/**
	 * Get Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Org_ID();

	String COLUMNNAME_AD_Org_ID = "AD_Org_ID";

	/**
	 * Set Pick to top level CU structure.
	 * Allows picking into a loose CU with no LU or TU packaging (CU as the top level).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAllowPickToStructure_CU (boolean AllowPickToStructure_CU);

	/**
	 * Get Pick to top level CU structure.
	 * Allows picking into a loose CU with no LU or TU packaging (CU as the top level).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowPickToStructure_CU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_AllowPickToStructure_CU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "AllowPickToStructure_CU", null);
	String COLUMNNAME_AllowPickToStructure_CU = "AllowPickToStructure_CU";

	/**
	 * Set Pick to LU/CU structure.
	 * Allows picking directly into an LU that holds CUs without an intermediate TU (pallet without cartons).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAllowPickToStructure_LU_CU (boolean AllowPickToStructure_LU_CU);

	/**
	 * Get Pick to LU/CU structure.
	 * Allows picking directly into an LU that holds CUs without an intermediate TU (pallet without cartons).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowPickToStructure_LU_CU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_AllowPickToStructure_LU_CU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "AllowPickToStructure_LU_CU", null);
	String COLUMNNAME_AllowPickToStructure_LU_CU = "AllowPickToStructure_LU_CU";

	/**
	 * Set Pick to LU/TU structure.
	 * Allows picking into a nested LU/TU structure (pallet with cartons/TUs).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAllowPickToStructure_LU_TU (boolean AllowPickToStructure_LU_TU);

	/**
	 * Get Pick to LU/TU structure.
	 * Allows picking into a nested LU/TU structure (pallet with cartons/TUs).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowPickToStructure_LU_TU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_AllowPickToStructure_LU_TU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "AllowPickToStructure_LU_TU", null);
	String COLUMNNAME_AllowPickToStructure_LU_TU = "AllowPickToStructure_LU_TU";

	/**
	 * Set Pick to top level TU structure.
	 * Allows picking into a standalone TU with no parent LU (TU as the top packaging level).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAllowPickToStructure_TU (boolean AllowPickToStructure_TU);

	/**
	 * Get Pick to top level TU structure.
	 * Allows picking into a standalone TU with no parent LU (TU as the top packaging level).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowPickToStructure_TU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_AllowPickToStructure_TU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "AllowPickToStructure_TU", null);
	String COLUMNNAME_AllowPickToStructure_TU = "AllowPickToStructure_TU";

	/**
	 * Set Best before date.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setBestBeforeDate (boolean BestBeforeDate);

	/**
	 * Get Best before date.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isBestBeforeDate();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_BestBeforeDate = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "BestBeforeDate", null);
	String COLUMNNAME_BestBeforeDate = "BestBeforeDate";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_Created = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "Created", null);
	String COLUMNNAME_Created = "Created";

	/**
	 * Get Created By.
	 * User who created this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCreatedBy();

	String COLUMNNAME_CreatedBy = "CreatedBy";

	/**
	 * Set Create Shipment Policy.
	 * Create Shipment Policy - Don't Create, Create Draft, Create and Complete
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCreateShipmentPolicy (java.lang.String CreateShipmentPolicy);

	/**
	 * Get Create Shipment Policy.
	 * Create Shipment Policy - Don't Create, Create Draft, Create and Complete
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getCreateShipmentPolicy();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_CreateShipmentPolicy = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "CreateShipmentPolicy", null);
	String COLUMNNAME_CreateShipmentPolicy = "CreateShipmentPolicy";

	/**
	 * Set Scannable Code Format.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_ScannableCode_Format_ID (int C_ScannableCode_Format_ID);

	/**
	 * Get Scannable Code Format.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_ScannableCode_Format_ID();

	ModelColumn<I_MobileUI_UserProfile_Picking, org.compiere.model.I_C_ScannableCode_Format> COLUMN_C_ScannableCode_Format_ID = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "C_ScannableCode_Format_ID", org.compiere.model.I_C_ScannableCode_Format.class);
	String COLUMNNAME_C_ScannableCode_Format_ID = "C_ScannableCode_Format_ID";

	/**
	 * Set CU quantity entry.
	 * How the CU quantity is entered when picking.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCUQtyEntryMode (java.lang.String CUQtyEntryMode);

	/**
	 * Get CU quantity entry.
	 * How the CU quantity is entered when picking.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getCUQtyEntryMode();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_CUQtyEntryMode = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "CUQtyEntryMode", null);
	String COLUMNNAME_CUQtyEntryMode = "CUQtyEntryMode";

	/**
	 * Set Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActive (boolean IsActive);

	/**
	 * Get Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActive();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsActive = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Active Workplace required.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActiveWorkplaceRequired (boolean IsActiveWorkplaceRequired);

	/**
	 * Get Active Workplace required.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActiveWorkplaceRequired();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsActiveWorkplaceRequired = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsActiveWorkplaceRequired", null);
	String COLUMNNAME_IsActiveWorkplaceRequired = "IsActiveWorkplaceRequired";

	/**
	 * Set Allow any Customer.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAllowAnyCustomer (boolean IsAllowAnyCustomer);

	/**
	 * Get Allow any Customer.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowAnyCustomer();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAllowAnyCustomer = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAllowAnyCustomer", null);
	String COLUMNNAME_IsAllowAnyCustomer = "IsAllowAnyCustomer";

	/**
	 * Set Allow completing partial picking jobs.
	 * Users can complete jobs on mobile without picking the full ordered quantity.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAllowCompletingPartialPickingJob (boolean IsAllowCompletingPartialPickingJob);

	/**
	 * Get Allow completing partial picking jobs.
	 * Users can complete jobs on mobile without picking the full ordered quantity.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowCompletingPartialPickingJob();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAllowCompletingPartialPickingJob = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAllowCompletingPartialPickingJob", null);
	String COLUMNNAME_IsAllowCompletingPartialPickingJob = "IsAllowCompletingPartialPickingJob";

	/**
	 * Set Allow picking any HU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAllowPickingAnyHU (boolean IsAllowPickingAnyHU);

	/**
	 * Get Allow picking any HU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowPickingAnyHU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAllowPickingAnyHU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAllowPickingAnyHU", null);
	String COLUMNNAME_IsAllowPickingAnyHU = "IsAllowPickingAnyHU";

	/**
	 * Set Allow Quick Pack All.
	 * Shows the "Schnelldruck" (quick-pack) button on the picking job: it fully picks all remaining open lines and completes the job. Despite its caption, nothing is printed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAllowQuickPackAll (boolean IsAllowQuickPackAll);

	/**
	 * Get Allow Quick Pack All.
	 * Shows the "Schnelldruck" (quick-pack) button on the picking job: it fully picks all remaining open lines and completes the job. Despite its caption, nothing is printed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowQuickPackAll();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAllowQuickPackAll = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAllowQuickPackAll", null);
	String COLUMNNAME_IsAllowQuickPackAll = "IsAllowQuickPackAll";

	/**
	 * Set Allow under-pick w/o reason.
	 * When enabled, the picker can record a lower quantity without specifying a reason (the dropdown gets an additional «Without reason» option).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAllowSkippingRejectedReason (boolean IsAllowSkippingRejectedReason);

	/**
	 * Get Allow under-pick w/o reason.
	 * When enabled, the picker can record a lower quantity without specifying a reason (the dropdown gets an additional «Without reason» option).
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAllowSkippingRejectedReason();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAllowSkippingRejectedReason = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAllowSkippingRejectedReason", null);
	String COLUMNNAME_IsAllowSkippingRejectedReason = "IsAllowSkippingRejectedReason";

	/**
	 * Set Always split HU.
	 * If checked, the selected HU is always split before picking.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAlwaysSplitHUsEnabled (boolean IsAlwaysSplitHUsEnabled);

	/**
	 * Get Always split HU.
	 * If checked, the selected HU is always split before picking.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAlwaysSplitHUsEnabled();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAlwaysSplitHUsEnabled = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAlwaysSplitHUsEnabled", null);
	String COLUMNNAME_IsAlwaysSplitHUsEnabled = "IsAlwaysSplitHUsEnabled";

	/**
	 * Set Anonymous HU Picked On the Fly.
	 * Allows picking a quantity without first scanning a source HU;
 the system automatically creates a new anonymous HU for it. Such picks are excluded from automatic transport-order assignment unless explicitly allowed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAnonymousHuPickedOnTheFly (boolean IsAnonymousHuPickedOnTheFly);

	/**
	 * Get Anonymous HU Picked On the Fly.
	 * Allows picking a quantity without first scanning a source HU;
 the system automatically creates a new anonymous HU for it. Such picks are excluded from automatic transport-order assignment unless explicitly allowed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAnonymousHuPickedOnTheFly();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAnonymousHuPickedOnTheFly = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAnonymousHuPickedOnTheFly", null);
	String COLUMNNAME_IsAnonymousHuPickedOnTheFly = "IsAnonymousHuPickedOnTheFly";

	/**
	 * Set Automatically set current TU.
	 * When a mobile picking job starts, sets the packing instruction marked 'Default For Picking' as the current TU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsAutoSetCurrentTU (boolean IsAutoSetCurrentTU);

	/**
	 * Get Automatically set current TU.
	 * When a mobile picking job starts, sets the packing instruction marked 'Default For Picking' as the current TU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isAutoSetCurrentTU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsAutoSetCurrentTU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsAutoSetCurrentTU", null);
	String COLUMNNAME_IsAutoSetCurrentTU = "IsAutoSetCurrentTU";

	/**
	 * Set Allow picking TU with catch weight.
	 * If activated and a packing instruction is included in the order line, it is assumed that it is a TU when Catch Weight is picked. Otherwise metasfresh assumes that it is a CU
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCatchWeightTUPickingEnabled (boolean IsCatchWeightTUPickingEnabled);

	/**
	 * Get Allow picking TU with catch weight.
	 * If activated and a packing instruction is included in the order line, it is assumed that it is a TU when Catch Weight is picked. Otherwise metasfresh assumes that it is a CU
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCatchWeightTUPickingEnabled();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsCatchWeightTUPickingEnabled = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsCatchWeightTUPickingEnabled", null);
	String COLUMNNAME_IsCatchWeightTUPickingEnabled = "IsCatchWeightTUPickingEnabled";

	/**
	 * Set Complete job automatically.
	 * Automatically completes the job when all lines are fulfilled.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCompleteJobAutomatically (boolean IsCompleteJobAutomatically);

	/**
	 * Get Complete job automatically.
	 * Automatically completes the job when all lines are fulfilled.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCompleteJobAutomatically();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsCompleteJobAutomatically = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsCompleteJobAutomatically", null);
	String COLUMNNAME_IsCompleteJobAutomatically = "IsCompleteJobAutomatically";

	/**
	 * Set Consider only scheduled jobs.
	 * When mass printing, only considers picking jobs that have been assigned to the operator's current workplace via Traffic Management. Distinct from "Active workplace required".
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsConsideredOnlyScheduledJobs (boolean IsConsideredOnlyScheduledJobs);

	/**
	 * Get Consider only scheduled jobs.
	 * When mass printing, only considers picking jobs that have been assigned to the operator's current workplace via Traffic Management. Distinct from "Active workplace required".
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isConsideredOnlyScheduledJobs();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsConsideredOnlyScheduledJobs = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsConsideredOnlyScheduledJobs", null);
	String COLUMNNAME_IsConsideredOnlyScheduledJobs = "IsConsideredOnlyScheduledJobs";

	/**
	 * Set Cap TU content to remaining qty.
	 * When enabled, the CU quantity taken from a scanned TU is capped to the remaining order qty (a TU may be picked partially). When disabled, the full TU capacity is always picked, even if that exceeds the order qty.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsConsiderSalesOrderCapacity (boolean IsConsiderSalesOrderCapacity);

	/**
	 * Get Cap TU content to remaining qty.
	 * When enabled, the CU quantity taken from a scanned TU is capped to the remaining order qty (a TU may be picked partially). When disabled, the full TU capacity is always picked, even if that exceeds the order qty.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isConsiderSalesOrderCapacity();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsConsiderSalesOrderCapacity = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsConsiderSalesOrderCapacity", null);
	String COLUMNNAME_IsConsiderSalesOrderCapacity = "IsConsiderSalesOrderCapacity";

	/**
	 * Set Show Picking Tray Suggestions.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsDisplayPickingSlotSuggestions (boolean IsDisplayPickingSlotSuggestions);

	/**
	 * Get Show Picking Tray Suggestions.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isDisplayPickingSlotSuggestions();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsDisplayPickingSlotSuggestions = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsDisplayPickingSlotSuggestions", null);
	String COLUMNNAME_IsDisplayPickingSlotSuggestions = "IsDisplayPickingSlotSuggestions";

	/**
	 * Set Filter by Barcode.
	 * Shows a button in the picking-jobs list that lets the list be filtered by scanning a barcode.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsFilterByBarcode (boolean IsFilterByBarcode);

	/**
	 * Get Filter by Barcode.
	 * Shows a button in the picking-jobs list that lets the list be filtered by scanning a barcode.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isFilterByBarcode();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsFilterByBarcode = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsFilterByBarcode", null);
	String COLUMNNAME_IsFilterByBarcode = "IsFilterByBarcode";

	/**
	 * Set Mass Printing.
	 * When enabled, the user can perform mass-printing of shipping labels for self-packed products by scanning one LU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsMassPrinting (boolean IsMassPrinting);

	/**
	 * Get Mass Printing.
	 * When enabled, the user can perform mass-printing of shipping labels for self-packed products by scanning one LU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isMassPrinting();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsMassPrinting = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsMassPrinting", null);
	String COLUMNNAME_IsMassPrinting = "IsMassPrinting";

	/**
	 * Set Kommissionierfach erforderlich.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsPickingSlotRequired (boolean IsPickingSlotRequired);

	/**
	 * Get Kommissionierfach erforderlich.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isPickingSlotRequired();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsPickingSlotRequired = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsPickingSlotRequired", null);
	String COLUMNNAME_IsPickingSlotRequired = "IsPickingSlotRequired";

	/**
	 * Set Ship after closing LU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsShipOnCloseLU (boolean IsShipOnCloseLU);

	/**
	 * Get Ship after closing LU.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isShipOnCloseLU();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsShipOnCloseLU = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsShipOnCloseLU", null);
	String COLUMNNAME_IsShipOnCloseLU = "IsShipOnCloseLU";

	/**
	 * Set Allow over-pick with prompt.
	 * When enabled, the picker can record more than the ordered qty;
 the over-delivery must be confirmed via a prompt. When disabled, over-picking is hard-blocked in the frontend ("N above max").
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsShowConfirmationPromptWhenOverPick (boolean IsShowConfirmationPromptWhenOverPick);

	/**
	 * Get Allow over-pick with prompt.
	 * When enabled, the picker can record more than the ordered qty;
 the over-delivery must be confirmed via a prompt. When disabled, over-picking is hard-blocked in the frontend ("N above max").
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isShowConfirmationPromptWhenOverPick();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsShowConfirmationPromptWhenOverPick = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsShowConfirmationPromptWhenOverPick", null);
	String COLUMNNAME_IsShowConfirmationPromptWhenOverPick = "IsShowConfirmationPromptWhenOverPick";

	/**
	 * Set Show Best Before of Last Picked Item .
	 * When enabled, the 'Best Before' date of the last picked item will be shown on each line.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsShowLastPickedBestBeforeDateForLines (boolean IsShowLastPickedBestBeforeDateForLines);

	/**
	 * Get Show Best Before of Last Picked Item .
	 * When enabled, the 'Best Before' date of the last picked item will be shown on each line.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isShowLastPickedBestBeforeDateForLines();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsShowLastPickedBestBeforeDateForLines = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsShowLastPickedBestBeforeDateForLines", null);
	String COLUMNNAME_IsShowLastPickedBestBeforeDateForLines = "IsShowLastPickedBestBeforeDateForLines";

	/**
	 * Set Show available qty per line.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsShowQtyAvailableForLines (boolean IsShowQtyAvailableForLines);

	/**
	 * Get Show available qty per line.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isShowQtyAvailableForLines();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsShowQtyAvailableForLines = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsShowQtyAvailableForLines", null);
	String COLUMNNAME_IsShowQtyAvailableForLines = "IsShowQtyAvailableForLines";

	/**
	 * Set Warn when guaranteed remaining shelf life is undercut.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsWarnShelfLifeUndercut (boolean IsWarnShelfLifeUndercut);

	/**
	 * Get Warn when guaranteed remaining shelf life is undercut.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isWarnShelfLifeUndercut();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_IsWarnShelfLifeUndercut = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "IsWarnShelfLifeUndercut", null);
	String COLUMNNAME_IsWarnShelfLifeUndercut = "IsWarnShelfLifeUndercut";

	/**
	 * Set Lot number.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setLotNumber (boolean LotNumber);

	/**
	 * Get Lot number.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isLotNumber();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_LotNumber = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "LotNumber", null);
	String COLUMNNAME_LotNumber = "LotNumber";

	/**
	 * Set Mobile UI Picking Profile.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setMobileUI_UserProfile_Picking_ID (int MobileUI_UserProfile_Picking_ID);

	/**
	 * Get Mobile UI Picking Profile.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getMobileUI_UserProfile_Picking_ID();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_MobileUI_UserProfile_Picking_ID = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "MobileUI_UserProfile_Picking_ID", null);
	String COLUMNNAME_MobileUI_UserProfile_Picking_ID = "MobileUI_UserProfile_Picking_ID";

	/**
	 * Set Name.
	 * Alphanumeric identifier of the entity.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setName (java.lang.String Name);

	/**
	 * Get Name.
	 * Alphanumeric identifier of the entity.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getName();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_Name = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "Name", null);
	String COLUMNNAME_Name = "Name";

	/**
	 * Set Pick above HU qty policy.
	 * What happens when more is picked than the scanned HU holds: Allow (the missing qty is made up by a virtual inventory) or Block
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setPickAboveHUQtyPolicy (java.lang.String PickAboveHUQtyPolicy);

	/**
	 * Get Pick above HU qty policy.
	 * What happens when more is picked than the scanned HU holds: Allow (the missing qty is made up by a virtual inventory) or Block
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getPickAboveHUQtyPolicy();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_PickAboveHUQtyPolicy = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "PickAboveHUQtyPolicy", null);
	String COLUMNNAME_PickAboveHUQtyPolicy = "PickAboveHUQtyPolicy";

	/**
	 * Set Aggregation Type.
	 * Defines how lines are grouped into one picking job: by order (with one shared LU for the whole order), by product (with the pick target at line level), or by delivery location.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setPickingJobAggregationType (java.lang.String PickingJobAggregationType);

	/**
	 * Get Aggregation Type.
	 * Defines how lines are grouped into one picking job: by order (with one shared LU for the whole order), by product (with the pick target at line level), or by delivery location.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getPickingJobAggregationType();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_PickingJobAggregationType = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "PickingJobAggregationType", null);
	String COLUMNNAME_PickingJobAggregationType = "PickingJobAggregationType";

	/**
	 * Set Picking line group by.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPickingLineGroupBy (@Nullable java.lang.String PickingLineGroupBy);

	/**
	 * Get Picking line group by.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getPickingLineGroupBy();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_PickingLineGroupBy = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "PickingLineGroupBy", null);
	String COLUMNNAME_PickingLineGroupBy = "PickingLineGroupBy";

	/**
	 * Set Picking line sort by.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPickingLineSortBy (@Nullable java.lang.String PickingLineSortBy);

	/**
	 * Get Picking line sort by.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getPickingLineSortBy();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_PickingLineSortBy = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "PickingLineSortBy", null);
	String COLUMNNAME_PickingLineSortBy = "PickingLineSortBy";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_MobileUI_UserProfile_Picking, Object> COLUMN_Updated = new ModelColumn<>(I_MobileUI_UserProfile_Picking.class, "Updated", null);
	String COLUMNNAME_Updated = "Updated";

	/**
	 * Get Updated By.
	 * User who updated this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getUpdatedBy();

	String COLUMNNAME_UpdatedBy = "UpdatedBy";
}
