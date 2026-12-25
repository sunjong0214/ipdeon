package com.ipdeon.wardrobe.presentation;

import java.util.List;

import com.ipdeon.wardrobe.application.ClothingSummary;

record ClothingListResponse(List<ClothingSummary> items) {
}
