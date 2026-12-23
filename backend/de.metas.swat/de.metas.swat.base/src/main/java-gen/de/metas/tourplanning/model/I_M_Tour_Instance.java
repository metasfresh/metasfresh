package de.metas.tourplanning.model;

import java.math.BigDecimal;
import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for M_Tour_Instance
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_M_Tour_Instance 
{

	String Table_Name = "M_Tour_Instance";

//	/** AD_Table_ID=540609 */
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
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_Created = new ModelColumn<>(I_M_Tour_Instance.class, "Created", null);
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
	 * Set CT final sent at.
	 * Time at which the tour instance was finally sent to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setCT_FinalSentAt (@Nullable java.sql.Timestamp CT_FinalSentAt);

	/**
	 * Get CT final sent at.
	 * Time at which the tour instance was finally sent to Connect-Transport.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.sql.Timestamp getCT_FinalSentAt();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_CT_FinalSentAt = new ModelColumn<>(I_M_Tour_Instance.class, "CT_FinalSentAt", null);
	String COLUMNNAME_CT_FinalSentAt = "CT_FinalSentAt";

	/**
	 * Set Delivery Date.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setDeliveryDate (java.sql.Timestamp DeliveryDate);

	/**
	 * Get Delivery Date.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getDeliveryDate();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_DeliveryDate = new ModelColumn<>(I_M_Tour_Instance.class, "DeliveryDate", null);
	String COLUMNNAME_DeliveryDate = "DeliveryDate";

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

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_IsActive = new ModelColumn<>(I_M_Tour_Instance.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set Transportation Order.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setM_ShipperTransportation_ID (int M_ShipperTransportation_ID);

	/**
	 * Get Transportation Order.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	int getM_ShipperTransportation_ID();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_M_ShipperTransportation_ID = new ModelColumn<>(I_M_Tour_Instance.class, "M_ShipperTransportation_ID", null);
	String COLUMNNAME_M_ShipperTransportation_ID = "M_ShipperTransportation_ID";

	/**
	 * Set Tour.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Tour_ID (int M_Tour_ID);

	/**
	 * Get Tour.
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Tour_ID();

	de.metas.tourplanning.model.I_M_Tour getM_Tour();

	void setM_Tour(de.metas.tourplanning.model.I_M_Tour M_Tour);

	ModelColumn<I_M_Tour_Instance, de.metas.tourplanning.model.I_M_Tour> COLUMN_M_Tour_ID = new ModelColumn<>(I_M_Tour_Instance.class, "M_Tour_ID", de.metas.tourplanning.model.I_M_Tour.class);
	String COLUMNNAME_M_Tour_ID = "M_Tour_ID";

	/**
	 * Set Tour Instance.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setM_Tour_Instance_ID (int M_Tour_Instance_ID);

	/**
	 * Get Tour Instance.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getM_Tour_Instance_ID();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_M_Tour_Instance_ID = new ModelColumn<>(I_M_Tour_Instance.class, "M_Tour_Instance_ID", null);
	String COLUMNNAME_M_Tour_Instance_ID = "M_Tour_Instance_ID";

	/**
	 * Set Processed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setProcessed (boolean Processed);

	/**
	 * Get Processed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isProcessed();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_Processed = new ModelColumn<>(I_M_Tour_Instance.class, "Processed", null);
	String COLUMNNAME_Processed = "Processed";

	/**
	 * Set Shipped Qty (LU).
	 * Shipped Qty (LU)
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyDelivered_LU (BigDecimal QtyDelivered_LU);

	/**
	 * Get Shipped Qty (LU).
	 * Shipped Qty (LU)
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyDelivered_LU();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_QtyDelivered_LU = new ModelColumn<>(I_M_Tour_Instance.class, "QtyDelivered_LU", null);
	String COLUMNNAME_QtyDelivered_LU = "QtyDelivered_LU";

	/**
	 * Set Shipped Qty (TU).
	 * Shipped Qty (TU)
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyDelivered_TU (BigDecimal QtyDelivered_TU);

	/**
	 * Get Shipped Qty (TU).
	 * Shipped Qty (TU)
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyDelivered_TU();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_QtyDelivered_TU = new ModelColumn<>(I_M_Tour_Instance.class, "QtyDelivered_TU", null);
	String COLUMNNAME_QtyDelivered_TU = "QtyDelivered_TU";

	/**
	 * Set Qty Ordered (LU).
	 * Qty Ordered (LU)
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyOrdered_LU (BigDecimal QtyOrdered_LU);

	/**
	 * Get Qty Ordered (LU).
	 * Qty Ordered (LU)
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyOrdered_LU();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_QtyOrdered_LU = new ModelColumn<>(I_M_Tour_Instance.class, "QtyOrdered_LU", null);
	String COLUMNNAME_QtyOrdered_LU = "QtyOrdered_LU";

	/**
	 * Set Qty Ordered (TU).
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyOrdered_TU (BigDecimal QtyOrdered_TU);

	/**
	 * Get Qty Ordered (TU).
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyOrdered_TU();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_QtyOrdered_TU = new ModelColumn<>(I_M_Tour_Instance.class, "QtyOrdered_TU", null);
	String COLUMNNAME_QtyOrdered_TU = "QtyOrdered_TU";

	/**
	 * Set Ausliefermenge (LU).
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyToDeliver_LU (BigDecimal QtyToDeliver_LU);

	/**
	 * Get Ausliefermenge (LU).
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyToDeliver_LU();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_QtyToDeliver_LU = new ModelColumn<>(I_M_Tour_Instance.class, "QtyToDeliver_LU", null);
	String COLUMNNAME_QtyToDeliver_LU = "QtyToDeliver_LU";

	/**
	 * Set Ausliefermenge (TU).
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setQtyToDeliver_TU (BigDecimal QtyToDeliver_TU);

	/**
	 * Get Ausliefermenge (TU).
	 *
	 * <br>Type: Quantity
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	BigDecimal getQtyToDeliver_TU();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_QtyToDeliver_TU = new ModelColumn<>(I_M_Tour_Instance.class, "QtyToDeliver_TU", null);
	String COLUMNNAME_QtyToDeliver_TU = "QtyToDeliver_TU";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_M_Tour_Instance, Object> COLUMN_Updated = new ModelColumn<>(I_M_Tour_Instance.class, "Updated", null);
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
