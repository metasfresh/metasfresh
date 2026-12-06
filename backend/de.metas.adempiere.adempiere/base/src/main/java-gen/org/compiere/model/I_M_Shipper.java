package org.compiere.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for M_Shipper
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_M_Shipper 
{

	String Table_Name = "M_Shipper";

//	/** AD_Table_ID=253 */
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
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_ID (int C_BPartner_ID);

	/**
	 * Get Business Partner.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getC_BPartner_ID();

	String COLUMNNAME_C_BPartner_ID = "C_BPartner_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_M_Shipper, Object> COLUMN_Created = new ModelColumn<>(I_M_Shipper.class, "Created", null);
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
	 * Set CT cut-off time.
	 * Cut-off time for the send to Connect-Transport.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_CutOffTime (java.sql.Timestamp CT_CutOffTime);

	/**
	 * Get CT cut-off time.
	 * Cut-off time for the send to Connect-Transport.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCT_CutOffTime();

	ModelColumn<I_M_Shipper, Object> COLUMN_CT_CutOffTime = new ModelColumn<>(I_M_Shipper.class, "CT_CutOffTime", null);
	String COLUMNNAME_CT_CutOffTime = "CT_CutOffTime";

	/**
	 * Set CT delivery agreement text.
	 * Delivery agreement text passed to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_DeliveryAgreementText (java.lang.String CT_DeliveryAgreementText);

	/**
	 * Get CT delivery agreement text.
	 * Delivery agreement text passed to Connect-Transport.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getCT_DeliveryAgreementText();

	ModelColumn<I_M_Shipper, Object> COLUMN_CT_DeliveryAgreementText = new ModelColumn<>(I_M_Shipper.class, "CT_DeliveryAgreementText", null);
	String COLUMNNAME_CT_DeliveryAgreementText = "CT_DeliveryAgreementText";

	/**
	 * Set CT final send deadline (min).
	 * Minutes after the cut-off until which the final send is retried.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_FinalSendDeadlineMin (int CT_FinalSendDeadlineMin);

	/**
	 * Get CT final send deadline (min).
	 * Minutes after the cut-off until which the final send is retried.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_FinalSendDeadlineMin();

	ModelColumn<I_M_Shipper, Object> COLUMN_CT_FinalSendDeadlineMin = new ModelColumn<>(I_M_Shipper.class, "CT_FinalSendDeadlineMin", null);
	String COLUMNNAME_CT_FinalSendDeadlineMin = "CT_FinalSendDeadlineMin";

	/**
	 * Set CT final send delay (min).
	 * Minutes after the cut-off until the final send.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_FinalSendDelayMin (int CT_FinalSendDelayMin);

	/**
	 * Get CT final send delay (min).
	 * Minutes after the cut-off until the final send.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_FinalSendDelayMin();

	ModelColumn<I_M_Shipper, Object> COLUMN_CT_FinalSendDelayMin = new ModelColumn<>(I_M_Shipper.class, "CT_FinalSendDelayMin", null);
	String COLUMNNAME_CT_FinalSendDelayMin = "CT_FinalSendDelayMin";

	/**
	 * Set CT final send retry (min).
	 * Minutes between retries of a failed final send.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_FinalSendRetryMin (int CT_FinalSendRetryMin);

	/**
	 * Get CT final send retry (min).
	 * Minutes between retries of a failed final send.
	 *
	 * <br>Type: Integer
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_FinalSendRetryMin();

	ModelColumn<I_M_Shipper, Object> COLUMN_CT_FinalSendRetryMin = new ModelColumn<>(I_M_Shipper.class, "CT_FinalSendRetryMin", null);
	String COLUMNNAME_CT_FinalSendRetryMin = "CT_FinalSendRetryMin";

	/**
	 * Set CT send start time.
	 * Time of day from which sends to Connect-Transport run hourly.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_SendStartTime (java.sql.Timestamp CT_SendStartTime);

	/**
	 * Get CT send start time.
	 * Time of day from which sends to Connect-Transport run hourly.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCT_SendStartTime();

	ModelColumn<I_M_Shipper, Object> COLUMN_CT_SendStartTime = new ModelColumn<>(I_M_Shipper.class, "CT_SendStartTime", null);
	String COLUMNNAME_CT_SendStartTime = "CT_SendStartTime";

	/**
	 * Set Description.
	 * Optional short description of the record.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setDescription (@Nullable java.lang.String Description);

	/**
	 * Get Description.
	 * Optional short description of the record.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getDescription();

	ModelColumn<I_M_Shipper, Object> COLUMN_Description = new ModelColumn<>(I_M_Shipper.class, "Description", null);
	String COLUMNNAME_Description = "Description";

	/**
	 * Set Internal Name.
	 * Generally used to give records a name that can be safely referenced from code.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setInternalName (@Nullable java.lang.String InternalName);

	/**
	 * Get Internal Name.
	 * Generally used to give records a name that can be safely referenced from code.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getInternalName();

	ModelColumn<I_M_Shipper, Object> COLUMN_InternalName = new ModelColumn<>(I_M_Shipper.class, "InternalName", null);
	String COLUMNNAME_InternalName = "InternalName";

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

	ModelColumn<I_M_Shipper, Object> COLUMN_IsActive = new ModelColumn<>(I_M_Shipper.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set API Carrier Advise.
	 * Determines whether the carrier advise is requested via the nShift API;
 this drives the Advise-Carrier button in mobile picking.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false (lazy loading)
	 */
	void setIsApiCarrierAdvise (boolean IsApiCarrierAdvise);

	/**
	 * Get API Carrier Advise.
	 * Determines whether the carrier advise is requested via the nShift API;
 this drives the Advise-Carrier button in mobile picking.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false (lazy loading)
	 */
	boolean isApiCarrierAdvise();

	ModelColumn<I_M_Shipper, Object> COLUMN_IsApiCarrierAdvise = new ModelColumn<>(I_M_Shipper.class, "IsApiCarrierAdvise", null);
	String COLUMNNAME_IsApiCarrierAdvise = "IsApiCarrierAdvise";

	/**
	 * Set Create Delivery Planning.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCreateDeliveryPlanning (boolean IsCreateDeliveryPlanning);

	/**
	 * Get Create Delivery Planning.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCreateDeliveryPlanning();

	ModelColumn<I_M_Shipper, Object> COLUMN_IsCreateDeliveryPlanning = new ModelColumn<>(I_M_Shipper.class, "IsCreateDeliveryPlanning", null);
	String COLUMNNAME_IsCreateDeliveryPlanning = "IsCreateDeliveryPlanning";

	/**
	 * Set CT enabled.
	 * The shipper is handled via Connect-Transport.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsCT_Enabled (boolean IsCT_Enabled);

	/**
	 * Get CT enabled.
	 * The shipper is handled via Connect-Transport.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isCT_Enabled();

	ModelColumn<I_M_Shipper, Object> COLUMN_IsCT_Enabled = new ModelColumn<>(I_M_Shipper.class, "IsCT_Enabled", null);
	String COLUMNNAME_IsCT_Enabled = "IsCT_Enabled";

	/**
	 * Set Default.
	 * Default value
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsDefault (boolean IsDefault);

	/**
	 * Get Default.
	 * Default value
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isDefault();

	ModelColumn<I_M_Shipper, Object> COLUMN_IsDefault = new ModelColumn<>(I_M_Shipper.class, "IsDefault", null);
	String COLUMNNAME_IsDefault = "IsDefault";

	/**
	 * Set Shipper.
	 * Method or manner of product delivery
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Shipper_ID (int M_Shipper_ID);

	/**
	 * Get Shipper.
	 * Method or manner of product delivery
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Shipper_ID();

	ModelColumn<I_M_Shipper, Object> COLUMN_M_Shipper_ID = new ModelColumn<>(I_M_Shipper.class, "M_Shipper_ID", null);
	String COLUMNNAME_M_Shipper_ID = "M_Shipper_ID";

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

	ModelColumn<I_M_Shipper, Object> COLUMN_Name = new ModelColumn<>(I_M_Shipper.class, "Name", null);
	String COLUMNNAME_Name = "Name";

	/**
	 * Set Pickup Time From.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setPickupTimeFrom (java.sql.Timestamp PickupTimeFrom);

	/**
	 * Get Pickup Time From.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getPickupTimeFrom();

	ModelColumn<I_M_Shipper, Object> COLUMN_PickupTimeFrom = new ModelColumn<>(I_M_Shipper.class, "PickupTimeFrom", null);
	String COLUMNNAME_PickupTimeFrom = "PickupTimeFrom";

	/**
	 * Set Abholung Uhrzeit bis.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setPickupTimeTo (java.sql.Timestamp PickupTimeTo);

	/**
	 * Get Abholung Uhrzeit bis.
	 *
	 * <br>Type: Time
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getPickupTimeTo();

	ModelColumn<I_M_Shipper, Object> COLUMN_PickupTimeTo = new ModelColumn<>(I_M_Shipper.class, "PickupTimeTo", null);
	String COLUMNNAME_PickupTimeTo = "PickupTimeTo";

	/**
	 * Set Priority.
	 * Priority of a document
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPriorityRule (@Nullable java.lang.String PriorityRule);

	/**
	 * Get Priority.
	 * Priority of a document
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getPriorityRule();

	ModelColumn<I_M_Shipper, Object> COLUMN_PriorityRule = new ModelColumn<>(I_M_Shipper.class, "PriorityRule", null);
	String COLUMNNAME_PriorityRule = "PriorityRule";

	/**
	 * Set Shipper Gateway.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setShipperGateway (@Nullable java.lang.String ShipperGateway);

	/**
	 * Get Shipper Gateway.
	 *
	 * <br>Type: List
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getShipperGateway();

	ModelColumn<I_M_Shipper, Object> COLUMN_ShipperGateway = new ModelColumn<>(I_M_Shipper.class, "ShipperGateway", null);
	String COLUMNNAME_ShipperGateway = "ShipperGateway";

	/**
	 * Set Tracking URL.
	 * URL of the shipper to track shipments
	 *
	 * <br>Type: URL
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setTrackingURL (@Nullable java.lang.String TrackingURL);

	/**
	 * Get Tracking URL.
	 * URL of the shipper to track shipments
	 *
	 * <br>Type: URL
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getTrackingURL();

	ModelColumn<I_M_Shipper, Object> COLUMN_TrackingURL = new ModelColumn<>(I_M_Shipper.class, "TrackingURL", null);
	String COLUMNNAME_TrackingURL = "TrackingURL";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_M_Shipper, Object> COLUMN_Updated = new ModelColumn<>(I_M_Shipper.class, "Updated", null);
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

	/**
	 * Set Search Key.
	 * Search key for the record in the format required - must be unique
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setValue (@Nullable java.lang.String Value);

	/**
	 * Get Search Key.
	 * Search key for the record in the format required - must be unique
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getValue();

	ModelColumn<I_M_Shipper, Object> COLUMN_Value = new ModelColumn<>(I_M_Shipper.class, "Value", null);
	String COLUMNNAME_Value = "Value";
}
