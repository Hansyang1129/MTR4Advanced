package cn.nansai.mtr4advanced.net;

import org.mtr.core.operation.ListDataResponse;
import org.mtr.core.serializer.JsonReader;
import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.serializer.SerializedDataBase;
import org.mtr.core.serializer.WriterBase;
import org.mtr.core.servlet.OperationProcessor;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.mapping.tool.PacketBufferReceiver;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.packet.PacketRequestResponseBase;

/**
 * 静默请求一份完整的 ListDataResponse（含所有 Route），只写进客户端 dashboard 数据，
 * 不打开任何界面。用途：刷轨界面的「按交路限速」在玩家没开过仪表板时也要能拿到交路列表。
 */
public final class PacketRailRouteDataRequest extends PacketRequestResponseBase {

	public PacketRailRouteDataRequest(PacketBufferReceiver packetBufferReceiver) {
		super(packetBufferReceiver);
	}

	private PacketRailRouteDataRequest(String content) {
		super(content);
	}

	@Override
	protected void runClientInbound(JsonReader jsonReader) {
		try {
			final MinecraftClientData dashboard = MinecraftClientData.getDashboardInstance();
			new ListDataResponse(jsonReader, dashboard).write();
			System.out.println("[MTR4A] route data received: routes=" + dashboard.routes.size());
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] route data apply failed: " + throwable);
		}
	}

	@Override
	protected PacketRequestResponseBase getInstance(String content) {
		return new PacketRailRouteDataRequest(content);
	}

	@Override
	protected SerializedDataBase getDataInstance(JsonReader jsonReader) {
		return new SerializedDataBase() {
			@Override
			public void updateData(ReaderBase readerBase) {
			}

			@Override
			public void serializeData(WriterBase writerBase) {
			}
		};
	}

	@Override
	protected String getKey() {
		return OperationProcessor.LIST_DATA;
	}

	@Override
	protected ResponseType responseType() {
		return ResponseType.PLAYER;
	}

	public static void request() {
		try {
			InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketRailRouteDataRequest(new JsonObject().toString()));
			System.out.println("[MTR4A] route data request sent");
		} catch (Throwable throwable) {
			System.out.println("[MTR4A] route data request failed: " + throwable);
		}
	}
}
