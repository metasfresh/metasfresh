package de.metas.connecttransport.model;

import java.math.BigDecimal;
import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for M_ReturnPickup
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_M_ReturnPickup 
{

	String Table_Name = "M_ReturnPickup";

//	/** AD_Table_ID=542668 */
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
	 * Set Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_ID (int C_BPartner_ID);

	/**
	 * Get Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_ID();

	String COLUMNNAME_C_BPartner_ID = "C_BPartner_ID";

	/**
	 * Set Location.
	 * Identifies the address of the business partner
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_Location_ID (int C_BPartner_Location_ID);

	/**
	 * Get Location.
	 * Identifies the address of the business partner
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_Location_ID();

	String COLUMNNAME_C_BPartner_Location_ID = "C_BPartner_Location_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_Created = new ModelColumn<>(I_M_ReturnPickup.class, "Created", null);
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
	 * Set CT delivery date.
	 * Delivery date the stop was sent with. A frozen copy: later changes to the calendar of non-business days do not change it.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_DeliveryDate (@Nullable java.sql.Timestamp CT_DeliveryDate);

	/**
	 * Get CT delivery date.
	 * Delivery date the stop was sent with. A frozen copy: later changes to the calendar of non-business days do not change it.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_DeliveryDate();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_DeliveryDate = new ModelColumn<>(I_M_ReturnPickup.class, "CT_DeliveryDate", null);
	String COLUMNNAME_CT_DeliveryDate = "CT_DeliveryDate";

	/**
	 * Set CT last event.
	 * Timestamp of the last applied Connect-Transport event.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_LastEventAt (@Nullable java.sql.Timestamp CT_LastEventAt);

	/**
	 * Get CT last event.
	 * Timestamp of the last applied Connect-Transport event.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_LastEventAt();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_LastEventAt = new ModelColumn<>(I_M_ReturnPickup.class, "CT_LastEventAt", null);
	String COLUMNNAME_CT_LastEventAt = "CT_LastEventAt";

	/**
	 * Set CT re-entry from run.
	 * Run date the order was taken out of by a cancel, a failure or a release;
 no later send of that run (hourly, final, re-upload) carries it. Cleared when a later run includes it.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ReEntryFromRunDate (@Nullable java.sql.Timestamp CT_ReEntryFromRunDate);

	/**
	 * Get CT re-entry from run.
	 * Run date the order was taken out of by a cancel, a failure or a release;
 no later send of that run (hourly, final, re-upload) carries it. Cleared when a later run includes it.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ReEntryFromRunDate();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_ReEntryFromRunDate = new ModelColumn<>(I_M_ReturnPickup.class, "CT_ReEntryFromRunDate", null);
	String COLUMNNAME_CT_ReEntryFromRunDate = "CT_ReEntryFromRunDate";

	/**
	 * Set CT result time.
	 * Time of the result of the stop according to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ResultAt (@Nullable java.sql.Timestamp CT_ResultAt);

	/**
	 * Get CT result time.
	 * Time of the result of the stop according to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_ResultAt();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_ResultAt = new ModelColumn<>(I_M_ReturnPickup.class, "CT_ResultAt", null);
	String COLUMNNAME_CT_ResultAt = "CT_ResultAt";

	/**
	 * Set CT result code.
	 * Result code of the stop according to Connect-Transport.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_ResultCode (int CT_ResultCode);

	/**
	 * Get CT result code.
	 * Result code of the stop according to Connect-Transport.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_ResultCode();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_ResultCode = new ModelColumn<>(I_M_ReturnPickup.class, "CT_ResultCode", null);
	String COLUMNNAME_CT_ResultCode = "CT_ResultCode";

	/**
	 * Set CT run date.
	 * Date of the Connect-Transport run in which the stop was sent.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_RunDate (@Nullable java.sql.Timestamp CT_RunDate);

	/**
	 * Get CT run date.
	 * Date of the Connect-Transport run in which the stop was sent.
	 *
	 * <br>Type: Date
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_RunDate();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_RunDate = new ModelColumn<>(I_M_ReturnPickup.class, "CT_RunDate", null);
	String COLUMNNAME_CT_RunDate = "CT_RunDate";

	/**
	 * Set CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_Send_ID (int CT_Send_ID);

	/**
	 * Get CT send.
	 * Send run to Connect-Transport for a tour instance.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getCT_Send_ID();

	ModelColumn<I_M_ReturnPickup, de.metas.connecttransport.model.I_CT_Send> COLUMN_CT_Send_ID = new ModelColumn<>(I_M_ReturnPickup.class, "CT_Send_ID", de.metas.connecttransport.model.I_CT_Send.class);
	String COLUMNNAME_CT_Send_ID = "CT_Send_ID";

	/**
	 * Set CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_StopKey (@Nullable java.lang.String CT_StopKey);

	/**
	 * Get CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_StopKey();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_StopKey = new ModelColumn<>(I_M_ReturnPickup.class, "CT_StopKey", null);
	String COLUMNNAME_CT_StopKey = "CT_StopKey";

	/**
	 * Set CT tour type.
	 * Tour type (night tour or day tour) in Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_TourType (@Nullable java.lang.String CT_TourType);

	/**
	 * Get CT tour type.
	 * Tour type (night tour or day tour) in Connect-Transport.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getCT_TourType();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_CT_TourType = new ModelColumn<>(I_M_ReturnPickup.class, "CT_TourType", null);
	String COLUMNNAME_CT_TourType = "CT_TourType";

	/**
	 * Set UOM.
	 * Unit of Measure
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_UOM_ID (int C_UOM_ID);

	/**
	 * Get UOM.
	 * Unit of Measure
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getC_UOM_ID();

	String COLUMNNAME_C_UOM_ID = "C_UOM_ID";

	/**
	 * Set Description.
	 * Optional short description of the record.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setDescription (@Nullable java.lang.String Description);

	/**
	 * Get Description.
	 * Optional short description of the record.
	 *
	 * <br>Type: Text
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getDescription();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_Description = new ModelColumn<>(I_M_ReturnPickup.class, "Description", null);
	String COLUMNNAME_Description = "Description";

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

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_IsActive = new ModelColumn<>(I_M_ReturnPickup.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set CT final sent.
	 * Set when the stop's final send succeeded. Kept as an indexed flag for the selection and the nightly re-entry;
 the same fact as the final send's snapshot.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCT_FinalSent (boolean IsCT_FinalSent);

	/**
	 * Get CT final sent.
	 * Set when the stop's final send succeeded. Kept as an indexed flag for the selection and the nightly re-entry;
 the same fact as the final send's snapshot.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCT_FinalSent();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_IsCT_FinalSent = new ModelColumn<>(I_M_ReturnPickup.class, "IsCT_FinalSent", null);
	String COLUMNNAME_IsCT_FinalSent = "IsCT_FinalSent";

	/**
	 * Set Receipt Line.
	 * Line on Receipt document
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_InOutLine_ID (int M_InOutLine_ID);

	/**
	 * Get Receipt Line.
	 * Line on Receipt document
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_InOutLine_ID();

	ModelColumn<I_M_ReturnPickup, org.compiere.model.I_M_InOutLine> COLUMN_M_InOutLine_ID = new ModelColumn<>(I_M_ReturnPickup.class, "M_InOutLine_ID", org.compiere.model.I_M_InOutLine.class);
	String COLUMNNAME_M_InOutLine_ID = "M_InOutLine_ID";

	/**
	 * Set Product.
	 * Product, Service, Item
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Product_ID (int M_Product_ID);

	/**
	 * Get Product.
	 * Product, Service, Item
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Product_ID();

	String COLUMNNAME_M_Product_ID = "M_Product_ID";

	/**
	 * Set Return pickup.
	 * Goods fetched from the customer with the next delivery to the address (one row per product).
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_ReturnPickup_ID (int M_ReturnPickup_ID);

	/**
	 * Get Return pickup.
	 * Goods fetched from the customer with the next delivery to the address (one row per product).
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_ReturnPickup_ID();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_M_ReturnPickup_ID = new ModelColumn<>(I_M_ReturnPickup.class, "M_ReturnPickup_ID", null);
	String COLUMNNAME_M_ReturnPickup_ID = "M_ReturnPickup_ID";

	/**
	 * Set Quantity.
	 * Quantity
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQty (BigDecimal Qty);

	/**
	 * Get Quantity.
	 * Quantity
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQty();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_Qty = new ModelColumn<>(I_M_ReturnPickup.class, "Qty", null);
	String COLUMNNAME_Qty = "Qty";

	/**
	 * Set Customer return.
	 * The customer return created when the goods of the return pickup were received.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setReturn_InOut_ID (int Return_InOut_ID);

	/**
	 * Get Customer return.
	 * The customer return created when the goods of the return pickup were received.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getReturn_InOut_ID();

	ModelColumn<I_M_ReturnPickup, org.compiere.model.I_M_InOut> COLUMN_Return_InOut_ID = new ModelColumn<>(I_M_ReturnPickup.class, "Return_InOut_ID", org.compiere.model.I_M_InOut.class);
	String COLUMNNAME_Return_InOut_ID = "Return_InOut_ID";

	/**
	 * Set Return pickup status.
	 * Open, sent, picked up, received or cancelled. Received and cancelled are final.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setReturnPickupStatus (java.lang.String ReturnPickupStatus);

	/**
	 * Get Return pickup status.
	 * Open, sent, picked up, received or cancelled. Received and cancelled are final.
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getReturnPickupStatus();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_ReturnPickupStatus = new ModelColumn<>(I_M_ReturnPickup.class, "ReturnPickupStatus", null);
	String COLUMNNAME_ReturnPickupStatus = "ReturnPickupStatus";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_M_ReturnPickup, Object> COLUMN_Updated = new ModelColumn<>(I_M_ReturnPickup.class, "Updated", null);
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
