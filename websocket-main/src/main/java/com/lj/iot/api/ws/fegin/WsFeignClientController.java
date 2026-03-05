package com.lj.iot.api.ws.fegin;

import com.alibaba.fastjson.JSON;
import com.lj.iot.api.ws.WS;
import com.lj.iot.common.base.vo.CommonResultVo;
import com.lj.iot.fegin.websocket.WsFeignClient;
import com.lj.iot.fegin.websocket.dto.WsResultVo;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @author xx
 */
@Slf4j
@RestController
public class WsFeignClientController implements WsFeignClient {

    @Override
    public CommonResultVo<String> send(WsResultVo wsResultVo) {
        if(StringUtils.isBlank(wsResultVo.getAppId())){
            return CommonResultVo.FAILURE_MSG("参数错误,必传appId!");
        }
        List<String> userList = wsResultVo.getUserIds();
        wsResultVo.setUserIds(null);
        WS.send(wsResultVo.getAppId(),userList, JSON.toJSONString(wsResultVo));
        return CommonResultVo.SUCCESS();
    }
}
