package de.metas.connecttransport.model;

import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_BPartner_DeliveryDay
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_BPartner_DeliveryDay 
{

	String Table_Name = "CT_BPartner_DeliveryDay";

//	/** AD_Table_ID=542664 */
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
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setC_BPartner_ID (int C_BPartner_ID);

	/**
	 * Get Business Partner.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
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

	ModelColumn<I_CT_BPartner_DeliveryDay, Object> COLUMN_Created = new ModelColumn<>(I_CT_BPartner_DeliveryDay.class, "Created", null);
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
	 * Set CT business partner delivery day.
	 * Delivery day of a business partner for Connect-Transport.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_BPartner_DeliveryDay_ID (int CT_BPartner_DeliveryDay_ID);

	/**
	 * Get CT business partner delivery day.
	 * Delivery day of a business partner for Connect-Transport.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_BPartner_DeliveryDay_ID();

	ModelColumn<I_CT_BPartner_DeliveryDay, Object> COLUMN_CT_BPartner_DeliveryDay_ID = new ModelColumn<>(I_CT_BPartner_DeliveryDay.class, "CT_BPartner_DeliveryDay_ID", null);
	String COLUMNNAME_CT_BPartner_DeliveryDay_ID = "CT_BPartner_DeliveryDay_ID";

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

	ModelColumn<I_CT_BPartner_DeliveryDay, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_BPartner_DeliveryDay.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_BPartner_DeliveryDay, Object> COLUMN_Updated = new ModelColumn<>(I_CT_BPartner_DeliveryDay.class, "Updated", null);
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
	 * Set Day of the Week.
	 * Day of the Week
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setWeekDay (java.lang.String WeekDay);

	/**
	 * Get Day of the Week.
	 * Day of the Week
	 *
	 * <br>Type: List
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getWeekDay();

	ModelColumn<I_CT_BPartner_DeliveryDay, Object> COLUMN_WeekDay = new ModelColumn<>(I_CT_BPartner_DeliveryDay.class, "WeekDay", null);
	String COLUMNNAME_WeekDay = "WeekDay";
}
