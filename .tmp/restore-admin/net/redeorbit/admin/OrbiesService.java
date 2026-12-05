/*
 * Decompiled with CFR 0.152.
 */
package net.redeorbit.admin;

import java.util.UUID;

public interface OrbiesService {
    public long balance(UUID var1);

    public boolean deposit(UUID var1, long var2);

    public boolean withdraw(UUID var1, long var2);
}

