package com.collegeorder.order.dto;

/**
 * 取消订单时可选填原因。
 */
public record CancelRequest(String reason) {
}
