package com.smartpay.dto;

   public class CreateOrderRequest {
   private Integer amount;
   private String currency;
   private String receipt;

   public Integer getAmount() {
   return amount;
   }

   public void setAmount(Integer amount) {
   this.amount = amount;
   }

   public String getCurrency() {
   return currency;
   }

   public void setCurrency(String currency) {
   this.currency = currency;
   }

   public String getReceipt() {
   return receipt;
   }

   public void setReceipt(String receipt) {
   this.receipt = receipt;
   }
   }