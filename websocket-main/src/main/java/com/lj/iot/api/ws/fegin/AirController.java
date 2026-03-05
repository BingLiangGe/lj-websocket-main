package com.lj.iot.api.ws.fegin;

import com.alibaba.fastjson.JSON;
import com.lj.iot.api.ws.WS;
import com.lj.iot.common.base.vo.CommonResultVo;
import com.lj.iot.fegin.websocket.dto.WsResultVo;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@RequestMapping("/api/open/socket")
@RestController
public class AirController {

    @RequestMapping("/send")
    public CommonResultVo<String> send( @RequestBody WsResultVo wsResultVo) {
        if(StringUtils.isBlank(wsResultVo.getAppId())){
            return CommonResultVo.FAILURE_MSG("参数错误,必传appId!");
        }
        List<String> userList = wsResultVo.getUserIds();
        wsResultVo.setUserIds(null);
        WS.send(wsResultVo.getAppId(),userList, JSON.toJSONString(wsResultVo));
        return CommonResultVo.SUCCESS();
    }

}
