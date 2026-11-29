package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Side;

/** Porte d'une pièce : une face d'une de ses cellules. */
public record Exit(Side side, Cell cell) {}
