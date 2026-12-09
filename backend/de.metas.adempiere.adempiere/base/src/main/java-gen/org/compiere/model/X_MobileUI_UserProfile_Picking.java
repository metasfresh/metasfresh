// Generated Model - DO NOT CHANGE
package org.compiere.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for MobileUI_UserProfile_Picking
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_MobileUI_UserProfile_Picking extends org.compiere.model.PO implements I_MobileUI_UserProfile_Picking, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = 1016212486L;

    /** Standard Constructor */
    public X_MobileUI_UserProfile_Picking (final Properties ctx, final int MobileUI_UserProfile_Picking_ID, @Nullable final String trxName)
    {
      super (ctx, MobileUI_UserProfile_Picking_ID, trxName);
    }

    /** Load Constructor */
    public X_MobileUI_UserProfile_Picking (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
    {
      super (ctx, rs, trxName);
    }


	/** Load Meta Data */
	@Override
	protected org.compiere.model.POInfo initPO(final Properties ctx)
	{
		return org.compiere.model.POInfo.getPOInfo(Table_Name);
	}

	@Override
	public void setAllowPickToStructure_CU (final boolean AllowPickToStructure_CU)
	{
		set_Value (COLUMNNAME_AllowPickToStructure_CU, AllowPickToStructure_CU);
	}

	@Override
	public boolean isAllowPickToStructure_CU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_AllowPickToStructure_CU);
	}

	@Override
	public void setAllowPickToStructure_LU_CU (final boolean AllowPickToStructure_LU_CU)
	{
		set_Value (COLUMNNAME_AllowPickToStructure_LU_CU, AllowPickToStructure_LU_CU);
	}

	@Override
	public boolean isAllowPickToStructure_LU_CU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_AllowPickToStructure_LU_CU);
	}

	@Override
	public void setAllowPickToStructure_LU_TU (final boolean AllowPickToStructure_LU_TU)
	{
		set_Value (COLUMNNAME_AllowPickToStructure_LU_TU, AllowPickToStructure_LU_TU);
	}

	@Override
	public boolean isAllowPickToStructure_LU_TU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_AllowPickToStructure_LU_TU);
	}

	@Override
	public void setAllowPickToStructure_TU (final boolean AllowPickToStructure_TU)
	{
		set_Value (COLUMNNAME_AllowPickToStructure_TU, AllowPickToStructure_TU);
	}

	@Override
	public boolean isAllowPickToStructure_TU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_AllowPickToStructure_TU);
	}

	@Override
	public void setBestBeforeDate (final boolean BestBeforeDate)
	{
		set_Value (COLUMNNAME_BestBeforeDate, BestBeforeDate);
	}

	@Override
	public boolean isBestBeforeDate() 
	{
		return get_ValueAsBoolean(COLUMNNAME_BestBeforeDate);
	}

	/** 
	 * CreateShipmentPolicy AD_Reference_ID=541839
	 * Reference name: Create Shipment Policy
	 */
	public static final int CREATESHIPMENTPOLICY_AD_Reference_ID=541839;
	/** DO_NOT_CREATE = NO */
	public static final String CREATESHIPMENTPOLICY_DO_NOT_CREATE = "NO";
	/** CREATE_DRAFT = DR */
	public static final String CREATESHIPMENTPOLICY_CREATE_DRAFT = "DR";
	/** CREATE_AND_COMPLETE = CO */
	public static final String CREATESHIPMENTPOLICY_CREATE_AND_COMPLETE = "CO";
	/** CREATE_COMPLETE_CLOSE = CL */
	public static final String CREATESHIPMENTPOLICY_CREATE_COMPLETE_CLOSE = "CL";
	@Override
	public void setCreateShipmentPolicy (final java.lang.String CreateShipmentPolicy)
	{
		set_Value (COLUMNNAME_CreateShipmentPolicy, CreateShipmentPolicy);
	}

	@Override
	public java.lang.String getCreateShipmentPolicy() 
	{
		return get_ValueAsString(COLUMNNAME_CreateShipmentPolicy);
	}

	@Override
	public void setC_ScannableCode_Format_ID (final int C_ScannableCode_Format_ID)
	{
		if (C_ScannableCode_Format_ID < 1) 
			set_Value (COLUMNNAME_C_ScannableCode_Format_ID, null);
		else 
			set_Value (COLUMNNAME_C_ScannableCode_Format_ID, C_ScannableCode_Format_ID);
	}

	@Override
	public int getC_ScannableCode_Format_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_ScannableCode_Format_ID);
	}

	/** 
	 * CUQtyEntryMode AD_Reference_ID=542157
	 * Reference name: CUQtyEntryMode
	 */
	public static final int CUQTYENTRYMODE_AD_Reference_ID=542157;
	/** MANUAL = MANUAL */
	public static final String CUQTYENTRYMODE_MANUAL = "MANUAL";
	/** SCAN_EACH_CU = SCAN_EACH_CU */
	public static final String CUQTYENTRYMODE_SCAN_EACH_CU = "SCAN_EACH_CU";
	/** SCAN_ONCE_ENTER_QTY = SCAN_ONCE_ENTER_QTY */
	public static final String CUQTYENTRYMODE_SCAN_ONCE_ENTER_QTY = "SCAN_ONCE_ENTER_QTY";
	@Override
	public void setCUQtyEntryMode (final java.lang.String CUQtyEntryMode)
	{
		set_Value (COLUMNNAME_CUQtyEntryMode, CUQtyEntryMode);
	}

	@Override
	public java.lang.String getCUQtyEntryMode() 
	{
		return get_ValueAsString(COLUMNNAME_CUQtyEntryMode);
	}

	@Override
	public void setIsActiveWorkplaceRequired (final boolean IsActiveWorkplaceRequired)
	{
		set_Value (COLUMNNAME_IsActiveWorkplaceRequired, IsActiveWorkplaceRequired);
	}

	@Override
	public boolean isActiveWorkplaceRequired() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsActiveWorkplaceRequired);
	}

	@Override
	public void setIsAllowAnyCustomer (final boolean IsAllowAnyCustomer)
	{
		set_Value (COLUMNNAME_IsAllowAnyCustomer, IsAllowAnyCustomer);
	}

	@Override
	public boolean isAllowAnyCustomer() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAllowAnyCustomer);
	}

	@Override
	public void setIsAllowCompletingPartialPickingJob (final boolean IsAllowCompletingPartialPickingJob)
	{
		set_Value (COLUMNNAME_IsAllowCompletingPartialPickingJob, IsAllowCompletingPartialPickingJob);
	}

	@Override
	public boolean isAllowCompletingPartialPickingJob() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAllowCompletingPartialPickingJob);
	}

	@Override
	public void setIsAllowPickingAnyHU (final boolean IsAllowPickingAnyHU)
	{
		set_Value (COLUMNNAME_IsAllowPickingAnyHU, IsAllowPickingAnyHU);
	}

	@Override
	public boolean isAllowPickingAnyHU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAllowPickingAnyHU);
	}

	@Override
	public void setIsAllowQuickPackAll (final boolean IsAllowQuickPackAll)
	{
		set_Value (COLUMNNAME_IsAllowQuickPackAll, IsAllowQuickPackAll);
	}

	@Override
	public boolean isAllowQuickPackAll() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAllowQuickPackAll);
	}

	@Override
	public void setIsAllowSkippingRejectedReason (final boolean IsAllowSkippingRejectedReason)
	{
		set_Value (COLUMNNAME_IsAllowSkippingRejectedReason, IsAllowSkippingRejectedReason);
	}

	@Override
	public boolean isAllowSkippingRejectedReason() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAllowSkippingRejectedReason);
	}

	@Override
	public void setIsAlwaysSplitHUsEnabled (final boolean IsAlwaysSplitHUsEnabled)
	{
		set_Value (COLUMNNAME_IsAlwaysSplitHUsEnabled, IsAlwaysSplitHUsEnabled);
	}

	@Override
	public boolean isAlwaysSplitHUsEnabled() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAlwaysSplitHUsEnabled);
	}

	@Override
	public void setIsAnonymousHuPickedOnTheFly (final boolean IsAnonymousHuPickedOnTheFly)
	{
		set_Value (COLUMNNAME_IsAnonymousHuPickedOnTheFly, IsAnonymousHuPickedOnTheFly);
	}

	@Override
	public boolean isAnonymousHuPickedOnTheFly() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAnonymousHuPickedOnTheFly);
	}

	@Override
	public void setIsAutoSetCurrentTU (final boolean IsAutoSetCurrentTU)
	{
		set_Value (COLUMNNAME_IsAutoSetCurrentTU, IsAutoSetCurrentTU);
	}

	@Override
	public boolean isAutoSetCurrentTU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsAutoSetCurrentTU);
	}

	@Override
	public void setIsCatchWeightTUPickingEnabled (final boolean IsCatchWeightTUPickingEnabled)
	{
		set_Value (COLUMNNAME_IsCatchWeightTUPickingEnabled, IsCatchWeightTUPickingEnabled);
	}

	@Override
	public boolean isCatchWeightTUPickingEnabled() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCatchWeightTUPickingEnabled);
	}

	@Override
	public void setIsCompleteJobAutomatically (final boolean IsCompleteJobAutomatically)
	{
		set_Value (COLUMNNAME_IsCompleteJobAutomatically, IsCompleteJobAutomatically);
	}

	@Override
	public boolean isCompleteJobAutomatically() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsCompleteJobAutomatically);
	}

	@Override
	public void setIsConsideredOnlyScheduledJobs (final boolean IsConsideredOnlyScheduledJobs)
	{
		set_Value (COLUMNNAME_IsConsideredOnlyScheduledJobs, IsConsideredOnlyScheduledJobs);
	}

	@Override
	public boolean isConsideredOnlyScheduledJobs() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsConsideredOnlyScheduledJobs);
	}

	@Override
	public void setIsConsiderSalesOrderCapacity (final boolean IsConsiderSalesOrderCapacity)
	{
		set_Value (COLUMNNAME_IsConsiderSalesOrderCapacity, IsConsiderSalesOrderCapacity);
	}

	@Override
	public boolean isConsiderSalesOrderCapacity() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsConsiderSalesOrderCapacity);
	}

	@Override
	public void setIsDisplayPickingSlotSuggestions (final boolean IsDisplayPickingSlotSuggestions)
	{
		set_Value (COLUMNNAME_IsDisplayPickingSlotSuggestions, IsDisplayPickingSlotSuggestions);
	}

	@Override
	public boolean isDisplayPickingSlotSuggestions() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsDisplayPickingSlotSuggestions);
	}

	@Override
	public void setIsFilterByBarcode (final boolean IsFilterByBarcode)
	{
		set_Value (COLUMNNAME_IsFilterByBarcode, IsFilterByBarcode);
	}

	@Override
	public boolean isFilterByBarcode() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsFilterByBarcode);
	}

	@Override
	public void setIsMassPrinting (final boolean IsMassPrinting)
	{
		set_Value (COLUMNNAME_IsMassPrinting, IsMassPrinting);
	}

	@Override
	public boolean isMassPrinting() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsMassPrinting);
	}

	@Override
	public void setIsPickingSlotRequired (final boolean IsPickingSlotRequired)
	{
		set_Value (COLUMNNAME_IsPickingSlotRequired, IsPickingSlotRequired);
	}

	@Override
	public boolean isPickingSlotRequired() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsPickingSlotRequired);
	}

	@Override
	public void setIsShipOnCloseLU (final boolean IsShipOnCloseLU)
	{
		set_Value (COLUMNNAME_IsShipOnCloseLU, IsShipOnCloseLU);
	}

	@Override
	public boolean isShipOnCloseLU() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShipOnCloseLU);
	}

	@Override
	public void setIsShowConfirmationPromptWhenOverPick (final boolean IsShowConfirmationPromptWhenOverPick)
	{
		set_Value (COLUMNNAME_IsShowConfirmationPromptWhenOverPick, IsShowConfirmationPromptWhenOverPick);
	}

	@Override
	public boolean isShowConfirmationPromptWhenOverPick() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShowConfirmationPromptWhenOverPick);
	}

	@Override
	public void setIsShowLastPickedBestBeforeDateForLines (final boolean IsShowLastPickedBestBeforeDateForLines)
	{
		set_Value (COLUMNNAME_IsShowLastPickedBestBeforeDateForLines, IsShowLastPickedBestBeforeDateForLines);
	}

	@Override
	public boolean isShowLastPickedBestBeforeDateForLines() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShowLastPickedBestBeforeDateForLines);
	}

	@Override
	public void setIsShowQtyAvailableForLines (final boolean IsShowQtyAvailableForLines)
	{
		set_Value (COLUMNNAME_IsShowQtyAvailableForLines, IsShowQtyAvailableForLines);
	}

	@Override
	public boolean isShowQtyAvailableForLines() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsShowQtyAvailableForLines);
	}

	@Override
	public void setIsWarnShelfLifeUndercut (final boolean IsWarnShelfLifeUndercut)
	{
		set_Value (COLUMNNAME_IsWarnShelfLifeUndercut, IsWarnShelfLifeUndercut);
	}

	@Override
	public boolean isWarnShelfLifeUndercut() 
	{
		return get_ValueAsBoolean(COLUMNNAME_IsWarnShelfLifeUndercut);
	}

	@Override
	public void setLotNumber (final boolean LotNumber)
	{
		set_Value (COLUMNNAME_LotNumber, LotNumber);
	}

	@Override
	public boolean isLotNumber() 
	{
		return get_ValueAsBoolean(COLUMNNAME_LotNumber);
	}

	@Override
	public void setMobileUI_UserProfile_Picking_ID (final int MobileUI_UserProfile_Picking_ID)
	{
		if (MobileUI_UserProfile_Picking_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_MobileUI_UserProfile_Picking_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_MobileUI_UserProfile_Picking_ID, MobileUI_UserProfile_Picking_ID);
	}

	@Override
	public int getMobileUI_UserProfile_Picking_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_MobileUI_UserProfile_Picking_ID);
	}

	@Override
	public void setName (final java.lang.String Name)
	{
		set_Value (COLUMNNAME_Name, Name);
	}

	@Override
	public java.lang.String getName() 
	{
		return get_ValueAsString(COLUMNNAME_Name);
	}

	/** 
	 * PickAboveHUQtyPolicy AD_Reference_ID=542161
	 * Reference name: Pick above HU qty policy
	 */
	public static final int PICKABOVEHUQTYPOLICY_AD_Reference_ID=542161;
	/** ALLOW = AL */
	public static final String PICKABOVEHUQTYPOLICY_ALLOW = "AL";
	/** BLOCK = BL */
	public static final String PICKABOVEHUQTYPOLICY_BLOCK = "BL";
	@Override
	public void setPickAboveHUQtyPolicy (final java.lang.String PickAboveHUQtyPolicy)
	{
		set_Value (COLUMNNAME_PickAboveHUQtyPolicy, PickAboveHUQtyPolicy);
	}

	@Override
	public java.lang.String getPickAboveHUQtyPolicy() 
	{
		return get_ValueAsString(COLUMNNAME_PickAboveHUQtyPolicy);
	}

	/** 
	 * PickingJobAggregationType AD_Reference_ID=541931
	 * Reference name: PickingJobAggregationType
	 */
	public static final int PICKINGJOBAGGREGATIONTYPE_AD_Reference_ID=541931;
	/** sales_order = sales_order */
	public static final String PICKINGJOBAGGREGATIONTYPE_Sales_order = "sales_order";
	/** product = product */
	public static final String PICKINGJOBAGGREGATIONTYPE_Product = "product";
	/** delivery_location = delivery_location */
	public static final String PICKINGJOBAGGREGATIONTYPE_Delivery_location = "delivery_location";
	@Override
	public void setPickingJobAggregationType (final java.lang.String PickingJobAggregationType)
	{
		set_Value (COLUMNNAME_PickingJobAggregationType, PickingJobAggregationType);
	}

	@Override
	public java.lang.String getPickingJobAggregationType() 
	{
		return get_ValueAsString(COLUMNNAME_PickingJobAggregationType);
	}

	/** 
	 * PickingLineGroupBy AD_Reference_ID=541899
	 * Reference name: PickingLineGroupByValues
	 */
	public static final int PICKINGLINEGROUPBY_AD_Reference_ID=541899;
	/** Product_Category = product_category */
	public static final String PICKINGLINEGROUPBY_Product_Category = "product_category";
	@Override
	public void setPickingLineGroupBy (final @Nullable java.lang.String PickingLineGroupBy)
	{
		set_Value (COLUMNNAME_PickingLineGroupBy, PickingLineGroupBy);
	}

	@Override
	public java.lang.String getPickingLineGroupBy() 
	{
		return get_ValueAsString(COLUMNNAME_PickingLineGroupBy);
	}

	/** 
	 * PickingLineSortBy AD_Reference_ID=541900
	 * Reference name: PickingLineSortByValues
	 */
	public static final int PICKINGLINESORTBY_AD_Reference_ID=541900;
	/** ORDER_LINE_SEQ_NO = ORDER_LINE_SEQ_NO */
	public static final String PICKINGLINESORTBY_ORDER_LINE_SEQ_NO = "ORDER_LINE_SEQ_NO";
	/** QTY_TO_PICK_ASC = QTY_TO_PICK_ASC */
	public static final String PICKINGLINESORTBY_QTY_TO_PICK_ASC = "QTY_TO_PICK_ASC";
	/** QTY_TO_PICK_DESC = QTY_TO_PICK_DESC */
	public static final String PICKINGLINESORTBY_QTY_TO_PICK_DESC = "QTY_TO_PICK_DESC";
	@Override
	public void setPickingLineSortBy (final @Nullable java.lang.String PickingLineSortBy)
	{
		set_Value (COLUMNNAME_PickingLineSortBy, PickingLineSortBy);
	}

	@Override
	public java.lang.String getPickingLineSortBy() 
	{
		return get_ValueAsString(COLUMNNAME_PickingLineSortBy);
	}
}