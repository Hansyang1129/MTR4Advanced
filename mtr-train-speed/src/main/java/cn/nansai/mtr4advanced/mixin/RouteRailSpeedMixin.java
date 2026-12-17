package cn.nansai.mtr4advanced.mixin;

import cn.nansai.mtr4advanced.api.RouteRailSpeedAccess;
import org.mtr.core.data.Route;
import org.mtr.core.data.RoutePlatformData;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.HashMap;
import java.util.HashSet;

/** Route 上的「交路 × 轨道限速」map 与该交路经过的轨道集合。字段懒初始化。 */
@Mixin(Route.class)
public class RouteRailSpeedMixin implements RouteRailSpeedAccess {

	@Unique
	private HashMap<String, Integer> mtr4a$railSpeeds;

	@Unique
	private HashSet<String> mtr4a$railHexIds;

	@Unique
	private ObjectArrayList<RoutePlatformData> mtr4a$platformSnapshot;

	@Unique
	private String mtr4a$nameSnapshot;

	@Unique
	private HashMap<String, Integer> mtr4a$speeds() {
		if (mtr4a$railSpeeds == null) {
			mtr4a$railSpeeds = new HashMap<>();
		}
		return mtr4a$railSpeeds;
	}

	@Unique
	private HashSet<String> mtr4a$rails() {
		if (mtr4a$railHexIds == null) {
			mtr4a$railHexIds = new HashSet<>();
		}
		return mtr4a$railHexIds;
	}

	@Override
	public int mtr4a$getRailSpeedKmh(String railHexId) {
		if (railHexId == null || railHexId.isEmpty()) {
			return -1;
		}
		final Integer value = mtr4a$speeds().get(railHexId);
		return value == null ? -1 : value;
	}

	@Override
	public void mtr4a$setRailSpeedKmh(String railHexId, int kilometersPerHour) {
		if (railHexId == null || railHexId.isEmpty()) {
			return;
		}
		if (kilometersPerHour < 0) {
			mtr4a$speeds().remove(railHexId);
		} else {
			mtr4a$speeds().put(railHexId, kilometersPerHour);
		}
	}

	@Override
	public String mtr4a$encodeRailSpeeds() {
		final StringBuilder builder = new StringBuilder();
		for (final java.util.Map.Entry<String, Integer> entry : mtr4a$speeds().entrySet()) {
			if (builder.length() > 0) {
				builder.append(';');
			}
			builder.append(entry.getKey()).append('=').append(entry.getValue());
		}
		return builder.toString();
	}

	@Override
	public void mtr4a$decodeRailSpeeds(String encoded) {
		mtr4a$speeds().clear();
		if (encoded == null || encoded.isEmpty()) {
			return;
		}
		for (final String part : encoded.split(";")) {
			final int eq = part.indexOf('=');
			if (eq > 0) {
				try {
					final int value = Integer.parseInt(part.substring(eq + 1));
					if (value >= 0) {
						mtr4a$speeds().put(part.substring(0, eq), value);
					}
				} catch (NumberFormatException ignored) {
				}
			}
		}
	}

	@Override
	public void mtr4a$addRailHexId(String railHexId) {
		if (railHexId != null && !railHexId.isEmpty()) {
			mtr4a$rails().add(railHexId);
		}
	}

	@Override
	public void mtr4a$clearRailHexIds() {
		mtr4a$rails().clear();
	}

	@Override
	public boolean mtr4a$hasRailHexId(String railHexId) {
		return railHexId != null && mtr4a$rails().contains(railHexId);
	}

	@Override
	public String mtr4a$encodeRailIds() {
		final StringBuilder builder = new StringBuilder();
		for (final String id : mtr4a$rails()) {
			if (builder.length() > 0) {
				builder.append(',');
			}
			builder.append(id);
		}
		return builder.toString();
	}

	@Override
	public void mtr4a$decodeRailIds(String encoded) {
		// 空串不动：客户端手里的交路可能没有这份集合（或服务端刚算好），不能让它把服务端结果清掉
		if (encoded == null || encoded.isEmpty()) {
			return;
		}
		mtr4a$rails().clear();
		for (final String part : encoded.split(",")) {
			if (!part.isEmpty()) {
				mtr4a$rails().add(part);
			}
		}
	}

	@Override
	public void mtr4a$snapshotBeforeUpdate() {
		try {
			final Route self = (Route) (Object) this;
			mtr4a$platformSnapshot = new ObjectArrayList<>(self.getRoutePlatforms());
			mtr4a$nameSnapshot = self.getName();
		} catch (Throwable ignored) {
		}
	}

	@Override
	public void mtr4a$restoreIfIncomplete() {
		try {
			final Route self = (Route) (Object) this;
			if (mtr4a$platformSnapshot != null && mtr4a$platformSnapshot.size() >= 2
					&& (self.getRoutePlatforms().isEmpty() || self.getRoutePlatforms().size() == 1)) {
				// 客户端主实例只保留附近站台：不完整更新会把站点清空、或只清剩玩家所在那一站 —— 这两种都挡住
				final int before = self.getRoutePlatforms().size();
				self.getRoutePlatforms().clear();
				self.getRoutePlatforms().addAll(mtr4a$platformSnapshot);
				System.out.println("[MTR4A] blocked incomplete route update (platforms " + mtr4a$platformSnapshot.size() + " -> " + before + "): route=" + self.getHexId());
			}
			if (mtr4a$nameSnapshot != null && !mtr4a$nameSnapshot.isEmpty() && (self.getName() == null || self.getName().isEmpty())) {
				self.setName(mtr4a$nameSnapshot);
			}
		} catch (Throwable ignored) {
		}
		mtr4a$platformSnapshot = null;
		mtr4a$nameSnapshot = null;
	}
}
