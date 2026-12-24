package com.talksy.messenger.data.model;

/**
 * Цвет профиля через подарок — GET/POST /profile/color (profile_color.py на сервере).
 * center/edge/text — hex-цвета из "задника" апгрейженного подарка (gift_upgrades.bd_*).
 */
public class ProfileColor {
    public long itemId;
    public String giftId = "";
    public String center = "";
    public String edge = "";
    public String text = "";
}
