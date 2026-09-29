package uk.co.ogauthority.pathfinder.service.team;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import uk.co.fivium.energyportal.serviceproviders.epmq.messages.ServiceProviderTeamRolesEpasMessage;
import uk.co.fivium.energyportal.starter.configuration.EnergyPortalAccountsConfigurationProperties;
import uk.co.fivium.energyportal.starter.serviceproviders.EnergyPortalServiceProviderTeamRolesUpdateHandler;
import uk.co.ogauthority.pathfinder.energyportal.model.entity.Person;
import uk.co.ogauthority.pathfinder.energyportal.model.entity.WebUserAccount;
import uk.co.ogauthority.pathfinder.energyportal.service.webuser.WebUserAccountService;
import uk.co.ogauthority.pathfinder.model.team.Team;

@Component
public class TeamRolesUpdateHandler implements EnergyPortalServiceProviderTeamRolesUpdateHandler {

  private static final Logger LOGGER = LoggerFactory.getLogger(TeamRolesUpdateHandler.class);

  private final TeamService teamService;
  private final String serviceName;
  private final WebUserAccountService webUserAccountService;

  TeamRolesUpdateHandler(
      TeamService teamService,
      EnergyPortalAccountsConfigurationProperties energyPortalAccountsConfigurationProperties,
      WebUserAccountService webUserAccountService
  ) {
    this.teamService = teamService;
    this.serviceName = energyPortalAccountsConfigurationProperties.serviceName();
    this.webUserAccountService = webUserAccountService;
  }

  @Override
  public void accept(ServiceProviderTeamRolesEpasMessage serviceProviderTeamRolesEpasMessage) {
    if (!serviceName.equals(serviceProviderTeamRolesEpasMessage.getService())) {
      return;
    }

    var requesterWuaId = serviceProviderTeamRolesEpasMessage.getServiceProviderUserTeamRolesDto().wuaId();
    var optionalRequesterWebUserAccount = webUserAccountService.getWebUserAccount(
        (int) requesterWuaId
    );

    if (optionalRequesterWebUserAccount.isEmpty()) {
      LOGGER.error("Can't resolve web user account from id {} when trying to update user roles from EPAS", requesterWuaId);
      return;
    }

    var deciderWuaId = serviceProviderTeamRolesEpasMessage.getDeciderWuaId();
    var optionalDeciderWebUserAccount = webUserAccountService.getWebUserAccount(
        deciderWuaId.intValue()
    );

    if (optionalDeciderWebUserAccount.isEmpty()) {
      LOGGER.error("Can't resolve web user account from id {} when trying to update user roles from EPAS", deciderWuaId);
      return;
    }

    var team = teamService.getTeamByResId(
        Integer.parseInt(serviceProviderTeamRolesEpasMessage.getServiceProviderUserTeamRolesDto().teamId())
    );

    var person = optionalRequesterWebUserAccount.get().getLinkedPerson();
    var roles = serviceProviderTeamRolesEpasMessage.getServiceProviderUserTeamRolesDto().roles();

    if (roles.isEmpty()) {
      removePersonFromTeam(team, person, optionalDeciderWebUserAccount.get());
      return;
    }

    teamService.addPersonToTeamInRoles(
        team,
        person,
        roles,
        optionalDeciderWebUserAccount.get()
    );
  }

  /**
   * EPAS sends an empty role set when a user is removed from the service. This can't be handled by
   * addPersonToTeamInRoles, as the update_user_roles procedure it calls is additive, so an empty role set would leave
   * the person's existing roles in place and would never revoke their access to the service. Removing the person from
   * the team instead clears their roles and revokes their service access when they hold no roles in any other team.
   */
  private void removePersonFromTeam(Team team, Person person, WebUserAccount actionPerformedBy) {
    if (!teamService.isPersonMemberOfTeam(person, team)) {
      LOGGER.info(
          "Person {} is not a member of team {}, so there are no roles to remove following an EPAS team roles update",
          person.getId().asInt(),
          team.getId()
      );
      return;
    }

    teamService.removePersonFromTeam(team, person, actionPerformedBy);
  }
}