package cn.nansai.mtr4advanced.net;

import cn.nansai.mtr4advanced.ServerDataHolder;
import cn.nansai.mtr4advanced.api.RouteRailSpeedAccess;
import cn.nansai.mtr4advanced.mixin.access.MainAccess;
import org.mtr.core.Main;
import org.mtr.core.data.Route;
import org.mtr.core.simulation.Simulator;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.com.google.gson.JsonArray;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mapping.holder.MinecraftServer;
import org.mtr.mapping.holder.ServerPlayerEntity;
import org.mtr.mapping.registry.PacketHandler;
import org.mtr.mapping.tool.PacketBufferReceiver;
import org.mtr.mapping.tool.PacketBufferSender;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;

/**
 * 「按交路限速」专用包（服务端权威）。
 *
 * <ul>
 *   <li>list：客户端给轨道 hex，服务端返回经过这条轨道的交路（id/name/color/当前配置限速）</li>
 *   <li>set：客户端只发 (轨道, 交路 id, 限速)，服务端在自己的 Route 对象上只改限速 map ——
 *       客户端不再回写整条 Route，交路数据不可能被不完整副本破坏</li>
 * </ul>
 */
public final class PacketRailSpeedSet extends PacketHandler {

	public static final class Entry {
		public final long id;
		public final String name;
		public final int color;
		public final int kilometersPerHour;

		private Entry(long id, String name, int color, int kilometersPerHour) {
			this.id = id;
			this.name = name;
			this.color = color;
			this.kilometersPerHour = kilometersPerHour;
		}
	}

	public static volatile String lastRail = "";
	public static volatile ObjectArrayList<Entry> entries = new ObjectArrayList<>();
	public static volatile long version = 0L;

	private static final String ACTION_LIST = "list";
	private static final String ACTION_SET = "set";

	private final String content;

	public PacketRailSpeedSet(PacketBufferReceiver packetBufferReceiver) {
		this.content = packetBufferReceiver.readString();
	}

	private PacketRailSpeedSet(String content) {
		this.content = content;
	}

	@Override
	public void write(PacketBufferSender packetBufferSender) {
		packetBufferSender.writeString(content);
	}

	public static void requestList(String railHexId) {
		try {
			final JsonObject json = new JsonObject();
			json.addProperty("action", ACTION_LIST);
			json.addProperty("rail", railHexId);
			InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketRailSpeedSet(json.toString()));
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] rail-speed list request failed: " + throwable);
		}
	}

	public static void setSpeed(String railHexId, long routeId, int kilometersPerHour) {
		try {
			final JsonObject json = new JsonObject();
			json.addProperty("action", ACTION_SET);
			json.addProperty("rail", railHexId);
			json.addProperty("routeId", routeId);
			json.addProperty("kph", kilometersPerHour);
			InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketRailSpeedSet(json.toString()));
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] rail-speed set failed: " + throwable);
		}
	}

	// ------------------------------------------------------------------ 客户端收到列表

	@Override
	public void runClient() {
		try {
			final JsonObject json = Utilities.parseJson(content);
			final String rail = json.get("rail").getAsString();
			final ObjectArrayList<Entry> parsed = new ObjectArrayList<>();
			final JsonArray routes = json.getAsJsonArray("routes");
			if (routes != null) {
				for (int i = 0; i < routes.size(); i++) {
					final JsonObject object = routes.get(i).getAsJsonObject();
					parsed.add(new Entry(
							object.get("id").getAsLong(),
							object.get("name").getAsString(),
							object.get("color").getAsInt(),
							object.get("kph").getAsInt()
					));
				}
			}
			entries = parsed;
			lastRail = rail;
			version++;
			System.out.println("[MTR4A] rail-speed-list rail=" + rail + " routes=" + parsed.size());
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] rail-speed-list apply failed: " + throwable);
		}
	}

	// ------------------------------------------------------------------ 服务端处理

	@Override
	public void runServer(MinecraftServer minecraftServer, ServerPlayerEntity serverPlayerEntity) {
		try {
			final JsonObject request = Utilities.parseJson(content);
			final String action = request.get("action").getAsString();
			final String rail = request.get("rail").getAsString();
			final Main main = ServerDataHolder.main;
			if (main == null) {
				return;
			}
			final ObjectImmutableList<Simulator> simulators = ((MainAccess) (Object) main).mtr4a$getSimulators();

			if (ACTION_SET.equals(action) && request.has("routeId")) {
				final long routeId = request.get("routeId").getAsLong();
				final int kilometersPerHour = request.get("kph").getAsInt();
				for (final Simulator simulator : simulators) {
					final Route route = simulator.routeIdMap.get(routeId);
					if (route != null) {
						((RouteRailSpeedAccess) (Object) route).mtr4a$setRailSpeedKmh(rail, kilometersPerHour);
						System.out.println("[MTR4A] rail-speed set route=" + route.getHexId() + " rail=" + rail + " kph=" + kilometersPerHour + " (takes effect on route refresh)");
						break;
					}
				}
			}

			final JsonArray routes = new JsonArray();
			for (final Simulator simulator : simulators) {
				for (final Route route : simulator.routes) {
					final RouteRailSpeedAccess access = (RouteRailSpeedAccess) (Object) route;
					if (access.mtr4a$hasRailHexId(rail)) {
						final JsonObject object = new JsonObject();
						object.addProperty("id", route.getId());
						object.addProperty("name", route.getName());
						object.addProperty("color", route.getColor());
						object.addProperty("kph", access.mtr4a$getRailSpeedKmh(rail));
						routes.add(object);
					}
				}
			}
			final JsonObject response = new JsonObject();
			response.addProperty("rail", rail);
			response.add("routes", routes);
			Init.REGISTRY.sendPacketToClient(serverPlayerEntity, new PacketRailSpeedSet(response.toString()));
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] rail-speed server handling failed: " + throwable);
		}
	}
}
