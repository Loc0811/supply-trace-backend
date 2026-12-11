package com.supplytrace;

import java.util.*;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.*;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class DatabaseConstraintTests {
    @Autowired JdbcTemplate jdbc;
    UUID userA,userB,companyA,companyB,memberA,memberB,workspace,product,source,cycle,order,invitation,award,batch,trip,stop,allocation,kg;
    private UUID row(String table,Object... fields) {
        UUID id=UUID.randomUUID();
        var names=new ArrayList<String>(); var values=new ArrayList<Object>(); var placeholders=new ArrayList<String>();
        names.add("id");values.add(id);placeholders.add("?");
        for(int i=0;i<fields.length;i+=2){String key=(String)fields[i];names.add(key);values.add(fields[i+1]);placeholders.add(key.endsWith("snapshot")?"?::jsonb":"?");}
        jdbc.update("insert into "+table+" ("+String.join(",",names)+") values ("+String.join(",",placeholders)+")",values.toArray());
        return id;
    }
    @BeforeEach void fixture() {
        userA=row("users","email",UUID.randomUUID()+"@a.test","password_hash","test-only","full_name","A");
        userB=row("users","email",UUID.randomUUID()+"@b.test","password_hash","test-only","full_name","B");
        companyA=row("companies","name","Supplier","owner_user_id",userA);
        companyB=row("companies","name","Buyer","owner_user_id",userB);
        memberA=row("company_memberships","company_id",companyA,"user_id",userA,"status","ACTIVE","joined_at",OffsetDateTime.now());
        memberB=row("company_memberships","company_id",companyB,"user_id",userB,"status","ACTIVE","joined_at",OffsetDateTime.now());
        workspace=row("workspaces","owner_company_id",companyB,"name","Buyer workspace","created_by",userB);
        kg=jdbc.queryForObject("select id from units where code='KG'",UUID.class);
        source=row("supplier_products","company_id",companyA,"code","SOURCE","name","Vegetables");
        product=row("workspace_products","workspace_id",workspace,"code","SKU","name","Vegetables","unit_id",kg);
        cycle=row("production_cycles","company_id",companyA,"supplier_product_id",source,"name","Cycle","production_type","CROP","started_on",java.time.LocalDate.now(),"created_by",userA);
        order=row("supply_orders","workspace_id",workspace,"workspace_product_id",product,"code","ORDER","selection_method","DIRECT","shipping_responsibility","SUPPLIER_ARRANGED","requested_quantity",100,"unit_id",kg,"product_snapshot","{}","status","AWARDED","created_by",userB);
        invitation=invite(); award=award(invitation);
        batch=batch(award,"LOT");
        var location=row("locations","company_id",companyA,"name","Pickup","address","Farm");
        trip=row("trips","organizer_company_id",companyA,"pickup_supplier_company_id",companyA,"carrier_company_id",companyA,"code","TRIP","pickup_location_id",location,"pickup_snapshot","{}","selection_method","INTERNAL","status","IN_TRANSIT","created_by",userA);
        stop=row("trip_stops","trip_id",trip,"sequence_number",1,"workspace_id",workspace,"destination_snapshot","{}");
        allocation=row("trip_batches","trip_id",trip,"pickup_supplier_company_id",companyA,"stop_id",stop,"batch_id",batch,"status","LOADED","allocated_at",OffsetDateTime.now(),"loaded_at",OffsetDateTime.now());
    }
    private UUID invite(){return row("supply_invitations","order_id",order,"supplier_company_id",companyA,"supplier_product_id",source,"offered_unit_price",1000,"status","ACCEPTED","created_by",userB,"expires_at",OffsetDateTime.now().plusDays(1));}
    private UUID award(UUID invite){return row("supply_awards","order_id",order,"supplier_company_id",companyA,"supplier_product_id",source,"invitation_id",invite,"unit_price",1000,"selected_by",userB,"selected_at",OffsetDateTime.now());}
    private UUID batch(UUID selected,String code){return row("batches","order_id",order,"award_id",selected,"supplier_company_id",companyA,"supplier_product_id",source,"production_cycle_id",cycle,"code",code,"prepared_quantity",100,"unit_id",kg,"status","READY");}
    private UUID receipt(int quantity,boolean pod){
        UUID receipt=row("goods_receipts","batch_id",batch,"trip_batch_id",allocation,"workspace_id",workspace,"expected_quantity",100,"received_quantity",quantity,"unit_id",kg,"received_by",userB,"received_at",OffsetDateTime.now());
        if(pod){var file=row("files","owner_company_id",companyB,"object_key",UUID.randomUUID()+".png","original_name","pod.png","content_type","image/png","size_bytes",100,"status","AVAILABLE","uploaded_by",userB);
            jdbc.update("insert into goods_receipt_files(receipt_id,file_id) values (?,?)",receipt,file);}
        return receipt;
    }
    private UUID inventory(UUID receipt,int quantity){return row("inventory_entries","workspace_id",workspace,"workspace_product_id",product,"batch_id",batch,"receipt_id",receipt,"quantity",quantity,"unit_id",kg);}
    @Test void blocksSecondCompanyEvenWhenFirstMembershipIsSuspended(){
        jdbc.update("update company_memberships set status='SUSPENDED' where id=?",memberA);
        assertThatThrownBy(() -> row("company_memberships","company_id",companyB,"user_id",userA,"status","ACTIVE","joined_at",OffsetDateTime.now())).isInstanceOf(DataIntegrityViolationException.class);
    }
    @Test void preventsCrossCompanyRoleAssignment(){
        var role=row("company_roles","company_id",companyA,"name","Manager","created_by",userA);
        assertThatThrownBy(() -> jdbc.update("insert into company_member_roles(company_id,membership_id,role_id,assigned_by) values (?,?,?,?)",companyA,memberB,role,userA)).isInstanceOf(DataIntegrityViolationException.class);
    }
    @Test void rejectsWrongPreparedQuantity(){assertThatThrownBy(() -> jdbc.update("update batches set prepared_quantity=99 where id=?",batch)).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void blocksTwoActiveSupplyAwards(){assertThatThrownBy(() -> award(invitation)).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void preservesRevokedHistoryAndAllowsOneReplacement(){
        jdbc.update("update trip_batches set status='RELEASED',released_at=now() where id=?",allocation);
        jdbc.update("update batches set status='CANCELLED',cancelled_at=now() where id=?",batch);
        jdbc.update("update supply_awards set status='REVOKED',revoked_by=?,revoked_at=now(),revocation_reason='test replacement' where id=?",userB,award);
        var replacement=award(invite());batch(replacement,"LOT2");
        assertThat(jdbc.queryForObject("select count(*) from supply_awards where order_id=?",Integer.class,order)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from batches where order_id=? and status <> 'CANCELLED'",Integer.class,order)).isEqualTo(1);
    }
    @Test void blocksCargoAllocatedToTwoTrips(){assertThatThrownBy(() -> row("trip_batches","trip_id",trip,"pickup_supplier_company_id",companyA,"stop_id",stop,"batch_id",batch,"status","ALLOCATED","allocated_at",OffsetDateTime.now())).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void receiptNeedsRecipientOwnedPodAtCommit(){receipt(98,false);assertThatThrownBy(() -> jdbc.execute("set constraints receipt_pod_guard immediate")).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void receiptIsImmutable(){var receipt=receipt(98,true);jdbc.execute("set constraints all immediate");assertThatThrownBy(() -> jdbc.update("update goods_receipts set received_quantity=97 where id=?",receipt)).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void duplicateReceiptCannotAddInventoryTwice(){var receipt=receipt(98,true);inventory(receipt,98);jdbc.execute("set constraints all immediate");assertThatThrownBy(() -> inventory(receipt,98)).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void acceptsZeroReceiptButRejectsZeroInventoryEntry(){var receipt=receipt(0,true);jdbc.execute("set constraints all immediate");assertThatThrownBy(() -> inventory(receipt,0)).isInstanceOf(DataIntegrityViolationException.class);}
    @Test void committedPodCannotBeRemovedOrExtended() {
        var confirmed=receipt(98,true);
        org.springframework.test.context.transaction.TestTransaction.flagForCommit();
        org.springframework.test.context.transaction.TestTransaction.end();
        try {
            assertThatThrownBy(() -> jdbc.update("delete from goods_receipt_files where receipt_id=?",confirmed)).isInstanceOf(DataIntegrityViolationException.class);
            var extra=row("files","owner_company_id",companyB,"object_key",UUID.randomUUID()+".png","original_name","later.png","content_type","image/png","size_bytes",100,"status","AVAILABLE","uploaded_by",userB);
            assertThatThrownBy(() -> jdbc.update("insert into goods_receipt_files(receipt_id,file_id) values (?,?)",confirmed,extra)).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            // Dedicated Testcontainers database only; remove committed fixture before next test.
            jdbc.execute("truncate table users cascade");
            org.springframework.test.context.transaction.TestTransaction.start();
        }
    }
    @Test void mappingApproverMustReferenceAnExistingUser() {
        var mapping=row("product_mappings","supplier_product_id",source,"workspace_product_id",product,"requested_by",userA);
        jdbc.update("update product_mappings set approved_by=? where id=?",userB,mapping);
        assertThatThrownBy(() -> jdbc.update("update product_mappings set approved_by=? where id=?",UUID.randomUUID(),mapping))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
    @Test void systemRoleRejectsUnknownStatus() {
        var role=row("system_roles","code",UUID.randomUUID().toString(),"name","Test role");
        assertOnlyActiveAndInactive("system_roles",role);
    }
    @Test void companyRoleRejectsUnknownStatus() {
        var role=row("company_roles","company_id",companyA,"name","Test role","created_by",userA);
        assertOnlyActiveAndInactive("company_roles",role);
    }
    @Test void workspaceRoleRejectsUnknownStatus() {
        var participant=row("workspace_companies","workspace_id",workspace,"company_id",companyB,"status","ACTIVE","joined_at",OffsetDateTime.now());
        var role=row("workspace_roles","workspace_company_id",participant,"name","Test role","created_by",userB);
        assertOnlyActiveAndInactive("workspace_roles",role);
    }
    @Test void activityTypeRejectsUnknownStatus() {
        var type=row("activity_types","company_id",companyA,"code","PACKAGING","name","Packaging");
        assertOnlyActiveAndInactive("activity_types",type);
    }
    private void assertOnlyActiveAndInactive(String table,UUID id) {
        assertThat(jdbc.queryForObject("select status from "+table+" where id=?",String.class,id)).isEqualTo("ACTIVE");
        jdbc.update("update "+table+" set status='INACTIVE' where id=?",id);
        assertThat(jdbc.queryForObject("select status from "+table+" where id=?",String.class,id)).isEqualTo("INACTIVE");
        assertThatThrownBy(() -> jdbc.update("update "+table+" set status='UNKNOWN' where id=?",id))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
