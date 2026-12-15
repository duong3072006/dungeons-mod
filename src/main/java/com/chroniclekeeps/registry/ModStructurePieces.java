package com.chroniclekeeps.registry;

import com.chroniclekeeps.ChronicleKeepsMod;
import com.chroniclekeeps.worldgen.piece.AtlantisCityPiece;
import com.chroniclekeeps.worldgen.piece.BanditKeepPiece;
import com.chroniclekeeps.worldgen.piece.BrokenHolySwordPiece;
import com.chroniclekeeps.worldgen.piece.CryptChamberPiece;
import com.chroniclekeeps.worldgen.piece.CryptEntrancePiece;
import com.chroniclekeeps.worldgen.piece.CryptHallPiece;
import com.chroniclekeeps.worldgen.piece.FrostIslePiece;
import com.chroniclekeeps.worldgen.piece.GothicCastlePiece;
import com.chroniclekeeps.worldgen.piece.GrandCathedralPiece;
import com.chroniclekeeps.worldgen.piece.HafsahOasisPiece;
import com.chroniclekeeps.worldgen.piece.HavaraElvenVillagePiece;
import com.chroniclekeeps.worldgen.piece.IceCastlePiece;
import com.chroniclekeeps.worldgen.piece.MeridianBasePiece;
import com.chroniclekeeps.worldgen.piece.RuinedShrinePiece;
import com.chroniclekeeps.worldgen.piece.SakuraCitadelPiece;
import com.chroniclekeeps.worldgen.piece.SchematicPiece;
import com.chroniclekeeps.worldgen.piece.TempleApproachPiece;
import com.chroniclekeeps.worldgen.piece.TempleCitadelPiece;
import com.chroniclekeeps.worldgen.piece.TempleCourtyardPiece;
import com.chroniclekeeps.worldgen.piece.TempleMarketPiece;
import com.chroniclekeeps.worldgen.piece.TempleTownPiece;
import com.chroniclekeeps.worldgen.piece.WatchtowerPiece;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

public final class ModStructurePieces {
	public static final StructurePieceType WATCHTOWER = register("watchtower_piece", WatchtowerPiece::new);
	public static final StructurePieceType RUINED_SHRINE = register("ruined_shrine_piece", RuinedShrinePiece::new);
	public static final StructurePieceType CRYPT_ENTRANCE = register("crypt_entrance_piece", CryptEntrancePiece::new);
	public static final StructurePieceType CRYPT_HALL = register("crypt_hall_piece", CryptHallPiece::new);
	public static final StructurePieceType CRYPT_CHAMBER = register("crypt_chamber_piece", CryptChamberPiece::new);
	public static final StructurePieceType BANDIT_KEEP = register("bandit_keep_piece", BanditKeepPiece::new);
	public static final StructurePieceType TEMPLE_APPROACH = register("temple_approach_piece", TempleApproachPiece::new);
	public static final StructurePieceType TEMPLE_COURTYARD = register("temple_courtyard_piece", TempleCourtyardPiece::new);
	public static final StructurePieceType TEMPLE_CITADEL = register("temple_citadel_piece", TempleCitadelPiece::new);
	public static final StructurePieceType TEMPLE_MARKET = register("temple_market_piece", TempleMarketPiece::new);
	public static final StructurePieceType TEMPLE_TOWN = register("temple_town_piece", TempleTownPiece::new);
	public static final StructurePieceType SAKURA_CITADEL = register("sakura_citadel_piece", SakuraCitadelPiece::new);
	public static final StructurePieceType MERIDIAN_BASE = register("meridian_base_piece", MeridianBasePiece::new);
	public static final StructurePieceType FROST_ISLE = register("frost_isle_piece", FrostIslePiece::new);
	public static final StructurePieceType GOTHIC_CASTLE = register("gothic_castle_piece", GothicCastlePiece::new);
	public static final StructurePieceType ATLANTIS_CITY = register("atlantis_city_piece", AtlantisCityPiece::new);
	public static final StructurePieceType GRAND_CATHEDRAL = register("grand_cathedral_piece", GrandCathedralPiece::new);
	public static final StructurePieceType ICE_CASTLE = register("ice_castle_piece", IceCastlePiece::new);
	public static final StructurePieceType HAVARA_ELVEN_VILLAGE = register("havara_elven_village_piece", HavaraElvenVillagePiece::new);
	public static final StructurePieceType HAFSAH_OASIS = register("hafsah_oasis_piece", HafsahOasisPiece::new);
	public static final StructurePieceType SCHEMATIC_PIECE = register("schematic_piece", SchematicPiece::new);
	public static final StructurePieceType BROKEN_HOLY_SWORD = register("broken_holy_sword_piece", BrokenHolySwordPiece::new);

	private ModStructurePieces() {
	}

	private static StructurePieceType register(String id, StructurePieceType.ContextlessType type) {
		return Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ChronicleKeepsMod.id(id), type);
	}

	public static void register() {
		// Static fields perform registration when this class is loaded.
	}
}

